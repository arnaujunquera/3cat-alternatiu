import Foundation

struct Channel: Identifiable, Hashable, Codable {
    let id: String
    let name: String
    let video: Bool

    var show: String = ""
    var image: URL?
    var onDemand: Bool { id.contains(":") }

    static let all = [
        Channel(id: "tv3", name: "TV3", video: true),
        Channel(id: "cr", name: "Catalunya Ràdio", video: false),
        Channel(id: "324", name: "3CatInfo", video: true),
        Channel(id: "esport3", name: "Esport3", video: true),
        Channel(id: "super3", name: "SX3", video: true),
        Channel(id: "c33", name: "33", video: true),
        Channel(id: "ic", name: "iCat", video: false),
        Channel(id: "cm", name: "Catalunya Música", video: false),
        Channel(id: "ci", name: "Catalunya Informació", video: false)
    ]

    struct Broadcast {
        let url: URL
        let programme: String?
    }

    static func json(_ url: URL) async throws -> [String: Any] {
        let (data, response) = try await URLSession.shared.data(from: url)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              let object = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        else { throw URLError(.badServerResponse) }
        return object
    }

    func resolve() async throws -> Broadcast {
        let location = try await Self.json(URL(string: "https://dinamics.ccma.cat/geo.json")!)
        let zones = ["CATALUNYA", "ESPANYA", "TOTS"]
        guard let geo = location["geo"] as? String, let zone = zones.firstIndex(of: geo)
        else { throw URLError(.cannotParseResponse) }
        let mediaKind = onDemand && !video ? "audio" : "video"
        let contentID = id.split(separator: ":").last.map(String.init) ?? id
        let response = try await Self.json(URL(string: "https://api-media.ccma.cat/pvideo/media.jsp?media=\(mediaKind)&versio=vast&idint=\(contentID)&profile=pc_3cat&desplacament=0")!)
        let now = (response["informacio"] as? [String: Any])?["arafem"] as? [String: Any]
        if let rights = (now?["drets"] as? [String: Any])?["geo"] as? [String: Any],
           rights[geo] as? Bool != true { throw URLError(.noPermissionsToReadFile) }
        let media = response["media"] as? [[String: Any]] ?? [response["media"] as? [String: Any] ?? [:]]
        for allowed in zones[zone...] {
            guard let source = media.first(where: { $0["geo"] as? String == allowed && (onDemand ? ["MP4","MP3","HLS"] : ["HLS"]).contains(($0["format"] as? String)?.uppercased() ?? "") }),
                  let address = (source["url"] as? String) ?? (source["url"] as? [[String:Any]])?.first?["file"] as? String, let url = URL(string: address),
                  url.scheme == "https", url.host != nil, url.user == nil else { continue }
            let programme = ["programa", "titol"].compactMap { now?[$0] as? String }.first { !$0.isEmpty }
            return Broadcast(url: url, programme: programme)
        }
        throw URLError(.resourceUnavailable)
    }
}
