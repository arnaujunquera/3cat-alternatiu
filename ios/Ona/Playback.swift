import AVFoundation
import MediaPlayer
import UIKit

@MainActor
final class Playback: ObservableObject {
    let player = AVPlayer()
    @Published var history = (UserDefaults.standard.data(forKey: "continueWatching").flatMap {
        try? JSONDecoder().decode([SavedEpisode].self, from: $0)
    }) ?? []
    private var restoringEpisode = false

    func checkpoint(force: Bool = false) {
        guard !restoringEpisode, let channel, channel.onDemand, let item = player.currentItem else { return }
        let pos = item.currentTime().seconds
        let length = item.duration.seconds
        guard pos.isFinite, length.isFinite, length > 0, pos >= 1 else { return }
        let previous = history.first { $0.id == channel.id }
        if length - pos < 1.5 {
            guard previous != nil else { return }
            history.removeAll { $0.id == channel.id }
        } else {
            guard abs(pos - (previous?.seconds ?? 0)) > (force ? 0.1 : 3) else { return }
            history.removeAll { $0.id == channel.id }
            history.insert(SavedEpisode(episode: channel, seconds: pos), at: 0)
        }
        UserDefaults.standard.set(try? JSONEncoder().encode(history), forKey: "continueWatching")
    }

    @Published var channel: Channel?
    @Published var programme: String?
    @Published var message: String?
    @Published var loading = false
    @Published var playing = false
    @Published var delay = 0.0
    @Published var window = 0.0
    @Published var sleepEnd: Date?
    private var liveLatency: Double?
    private var rateObservation: NSKeyValueObservation?
    private var request: Task<Void, Never>?
    private var guide: Task<Void, Never>?
    private var sleepTask: Task<Void, Never>?
    private var observer: Any?
    private var status: NSKeyValueObservation?

    init() {
        observer = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: 0.5, preferredTimescale: 600), queue: .main) { [weak self] _ in
            Task { @MainActor in self?.refresh() }
        }
        rateObservation = player.observe(\.rate, options: [.new]) { [weak self] _, _ in
            Task { @MainActor in self?.refresh() }
        }
        let remote = MPRemoteCommandCenter.shared()
        remote.playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.play() }
            return .success
        }
        remote.pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.pause() }
            return .success
        }
        for (command, seconds) in [(remote.skipBackwardCommand, -15.0), (remote.skipForwardCommand, 15.0)] {
            command.preferredIntervals = [15]
            command.addTarget { [weak self] _ in
                Task { @MainActor in guard let self else { return }; self.seek(behind: self.delay - seconds) }
                return .success
            }
        }
    }

    var savedChannel: Channel? { Channel.all.first { $0.id == UserDefaults.standard.string(forKey: "pausedChannel") } }

    func select(_ next: Channel, resume: Bool = false) {
        request?.cancel()
        loading = true
        message = nil
        request = Task {
            defer { if !Task.isCancelled { loading = false } }
            do {
                let broadcast = try await next.resolve()
                try Task.checkCancellation()
                let audio = AVAudioSession.sharedInstance()
                try audio.setCategory(.playback, mode: .default)
                try audio.setActive(true)
                checkpoint(force: true)
                guide?.cancel()
                if next.video { setTimer(nil) }
                player.pause()
                let item = AVPlayerItem(url: broadcast.url)
                restoringEpisode = next.onDemand
                channel = next
                programme = broadcast.programme
                liveLatency = nil
                delay = 0
                window = 0
                let stamp = resume ? UserDefaults.standard.object(forKey: "pausedDate") as? Date : nil
                player.replaceCurrentItem(with: item)
                status = item.observe(\.status, options: [.initial, .new]) { [weak self] observed, _ in
                    Task { @MainActor in
                        guard let self, self.player.currentItem === observed else { return }
                        switch observed.status {
                        case .readyToPlay:
                            if next.onDemand {
                                if let saved = self.history.first(where: { $0.id == next.id }) {
                                    await observed.seek(to: CMTime(seconds: saved.seconds, preferredTimescale: 600))
                                }
                                guard self.player.currentItem === observed else { return }
                                self.restoringEpisode = false
                                self.play()
                                return
                            }
                            if let range = observed.seekableTimeRanges.last?.timeRangeValue {
                                let offset = range.end.seconds - observed.currentTime().seconds
                                if offset.isFinite && offset >= 0 { self.liveLatency = offset }
                            }
                            if let stamp, let now = observed.currentDate(), let range = observed.seekableTimeRanges.last?.timeRangeValue {
                                let target = observed.currentTime().seconds + stamp.timeIntervalSince(now)
                                if target >= range.start.seconds, target <= range.end.seconds {
                                    await observed.seek(to: CMTime(seconds: target, preferredTimescale: 600))
                                    guard self.player.currentItem === observed else { return }
                                }
                            }
                            self.play()
                        case .failed: self.message = next.onDemand ? "No s’ha pogut reproduir l’episodi." : "No s’ha pogut reproduir el directe."
                        default: break
                        }
                    }
                }
                updateMetadata()
                if next.onDemand { return }
                guide = Task {
                    while !Task.isCancelled {
                        try? await Task.sleep(nanoseconds: 60_000_000_000)
                        guard !Task.isCancelled else { return }
                        if let current = try? await next.resolve(), !Task.isCancelled {
                            programme = current.programme
                            updateMetadata()
                        }
                    }
                }
            } catch {
                if !Task.isCancelled { message = next.onDemand ? "L’episodi no està disponible en aquesta ubicació o connexió." : "El directe no està disponible en aquesta ubicació o connexió." }
            }
        }
    }

    func play() {
        player.play()
        UserDefaults.standard.removeObject(forKey: "pausedChannel")
        refresh()
    }

    func pause() {
        player.pause()
        checkpoint(force: true)
        if channel?.onDemand == true { refresh(); return }
        UserDefaults.standard.set(channel?.id, forKey: "pausedChannel")
        UserDefaults.standard.set(player.currentItem?.currentDate(), forKey: "pausedDate")
        refresh()
    }

    func seek(behind seconds: Double) {
        guard let range = player.currentItem?.seekableTimeRanges.last?.timeRangeValue else { return }
        let target = max(range.start.seconds, range.end.seconds - (liveLatency ?? 0) - max(0, seconds))
        player.seek(to: CMTime(seconds: target, preferredTimescale: 600))
    }

    private func refresh() {
        playing = player.rate != 0
        if channel?.onDemand == true, let item = player.currentItem {
            window = item.duration.seconds.isFinite ? item.duration.seconds : 0
            delay = max(0, window - item.currentTime().seconds)
            checkpoint()
        } else if let range = player.currentItem?.seekableTimeRanges.last?.timeRangeValue {
            let offset = range.end.seconds - player.currentTime().seconds
            guard offset.isFinite, range.duration.seconds.isFinite else { return }
            if liveLatency == nil && playing { liveLatency = max(0, offset) }
            window = max(0, range.duration.seconds - (liveLatency ?? 0))
            delay = max(0, offset - (liveLatency ?? 0))
        }
    }

    func setTimer(_ minutes: Int?) {
        sleepTask?.cancel()
        sleepEnd = minutes.map { Date().addingTimeInterval(Double($0 * 60)) }
        guard let minutes else { return }
        sleepTask = Task {
            try? await Task.sleep(nanoseconds: UInt64(minutes) * 60_000_000_000)
            guard !Task.isCancelled else { return }
            pause()
            sleepEnd = nil
        }
    }

    private func updateMetadata() {
        guard let channel else { return }
        var info: [String: Any] = [MPMediaItemPropertyTitle: channel.name, MPNowPlayingInfoPropertyIsLiveStream: !channel.onDemand]
        info[MPMediaItemPropertyArtist] = channel.onDemand ? channel.show : programme
        if let image = UIImage(systemName: channel.video ? "tv" : "radio") {
            info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
