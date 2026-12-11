import SwiftUI
import AVKit

@main
struct OnaApp: App {
    @StateObject private var playback = Playback()
    var body: some Scene { WindowGroup { Home(model: playback) } }
}

struct VideoSurface: UIViewControllerRepresentable {
    let player: AVPlayer
    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let view = AVPlayerViewController()
        view.player = player
        view.allowsPictureInPicturePlayback = true
        view.canStartPictureInPictureAutomaticallyFromInline = true
        view.updatesNowPlayingInfoCenter = false
        return view
    }
    func updateUIViewController(_ view: AVPlayerViewController, context: Context) {}
}

struct AudioRoutePicker: UIViewRepresentable {
    func makeUIView(context: Context) -> AVRoutePickerView { AVRoutePickerView() }
    func updateUIView(_ uiView: AVRoutePickerView, context: Context) {}
}

struct Home: View {
    @ObservedObject var model: Playback
    @AppStorage("homeChannels") var home = "tv3,cr"
    @State private var catalogue = false
    @Environment(\.scenePhase) var phase
    @State private var picker = false
    @State private var drag: Double?
    var pins: [String] { home.components(separatedBy: ",") }
    var body: some View {
        NavigationStack {
            List {
                Button { catalogue = true } label: { Label("Cerca al catàleg", systemImage: "magnifyingglass") }
                if model.channel == nil, let saved = model.history.first {
                    Button("Continua · " + saved.episode.name) { model.select(saved.episode) }
                }
                if let channel = model.channel {
                    Section {
                        if channel.video { VideoSurface(player: model.player).aspectRatio(16/9, contentMode: .fit) }
                        Label(channel.name, systemImage: channel.video ? "tv" : "radio").font(.title2.bold())
                        if let programme = model.programme { Text("Ara en antena · " + programme).foregroundStyle(.secondary) }
                        if model.window > 0 {
                            Slider(value: Binding(get: { drag ?? max(0, model.window-model.delay) }, set: { drag = $0 }),
                                   in: 0...model.window, onEditingChanged: { editing in
                                if !editing, let drag { model.seek(behind: model.window - drag); self.drag = nil }
                            }).accessibilityLabel("Posició de reproducció")
                        }
                        if !channel.onDemand { HStack {
                            Text(model.delay > 12 ? String(format: "En diferit · −%d:%02d", Int(model.delay)/60, Int(model.delay)%60) : "En directe")
                            Spacer()
                            Button("Tornar al directe") { model.seek(behind: 0) }.opacity(model.delay > 12 ? 1 : 0)
                                .disabled(model.delay <= 12).accessibilityHidden(model.delay <= 12)
                        }.font(.caption) }
                        HStack(spacing: 36) {
                            Button { model.seek(behind: model.delay+15) } label: { Image(systemName: "gobackward.15") }.disabled(model.window == 0).accessibilityLabel("Retrocedeix 15 segons")
                            Button { model.playing ? model.pause() : model.play() } label: { Image(systemName: model.playing ? "pause.fill" : "play.fill") }.accessibilityLabel(model.playing ? "Pausa" : "Reprodueix")
                            Button { model.seek(behind: model.delay-15) } label: { Image(systemName: "goforward.15") }.disabled(model.delay <= (channel.onDemand ? 1 : 12)).accessibilityLabel("Avança 15 segons")
                        }.font(.title).frame(maxWidth: .infinity).buttonStyle(.borderless)
                        if !channel.video {
                            Menu {
                                ForEach([1,5,15,30,45,60], id: \.self) { m in Button("\(m) min") { model.setTimer(m) } }
                                if model.sleepEnd != nil { Button("Desactiva") { model.setTimer(nil) } }
                            } label: { Label(model.sleepEnd.map { "S’apaga a " + $0.formatted(date: .omitted, time: .shortened) } ?? "Temporitzador", systemImage: "timer") }
                        }
                    }
                } else if let saved = model.savedChannel { Button("Reprèn " + saved.name) { model.select(saved, resume: true) } }
                if model.loading { ProgressView("Carregant…") }
                if let message = model.message { Text(message).foregroundStyle(.secondary) }
                Section("Canals") {
                    ForEach(Channel.all.filter { pins.contains($0.id) }) { c in
                        Button { model.select(c) } label: { Label(c.name, systemImage: c.video ? "tv" : "radio") }
                    }
                }
            }.navigationTitle("Ona").toolbar { Button("Més canals") { picker = true }; AudioRoutePicker().frame(width: 44, height: 44).accessibilityLabel("AirPlay") }
            .onChange(of: phase) { if $0 != .active { model.checkpoint(force: true) } }
            .sheet(isPresented: $catalogue) { Catalogue(model: model) }
            .sheet(isPresented: $picker) {
                NavigationStack {
                    List(Channel.all) { c in
                        HStack {
                            Button(c.name) { picker = false; model.select(c) }
                            Spacer()
                            Button { home = (pins.contains(c.id) ? pins.filter { $0 != c.id } : pins + [c.id]).joined(separator: ",") }
                                label: { Image(systemName: pins.contains(c.id) ? "star.fill" : "star") }
                                .accessibilityLabel(pins.contains(c.id) ? "Treu de l’inici" : "Afegeix a l’inici")
                        }.buttonStyle(.borderless)
                    }.navigationTitle("Més canals").toolbar { Button("Tanca") { picker = false } }
                }
            }
        }.tint(.orange).environment(\.locale, Locale(identifier: "ca"))
    }
}
