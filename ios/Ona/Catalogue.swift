import SwiftUI

struct SavedEpisode: Identifiable, Codable {
    let episode: Channel
    let seconds: Double
    var id: String { episode.id }
}

struct Catalogue: View {
    @ObservedObject var model: Playback
    @Environment(\.dismiss) var dismiss
    @State private var query = ""
    @State private var video = true
    struct Show: Identifiable {
        let id: Int
        let name: String
        let summary: String
        let image: URL?
    }
    @State private var shows: [Show] = []
    @State private var show: Show?
    @State private var page = 1
    @State private var retry = 0
    @State private var results: [Channel] = []
    @State private var more = false
    @State private var loading = true
    @State private var failed = false

    func select(_ episode: Channel) { dismiss(); model.select(episode) }

    var body: some View {
        NavigationStack {
            List {
                Picker("Tipus", selection: $video) { Text("Televisió").tag(true); Text("Ràdio i pòdcasts").tag(false) }.pickerStyle(.segmented)
                if query.isEmpty && !model.history.isEmpty {
                    Section("Continua") {
                        ForEach(model.history) { b in Button { select(b.episode) } label: {
                            CatalogueRow(title: b.episode.name, source: b.episode.show, image: b.episode.image,
                                         video: b.episode.video, progress: String(format: "Reprèn a %d:%02d", Int(b.seconds)/60, Int(b.seconds)%60))
                        } }
                    }
                }
                if show == nil && !shows.isEmpty {
                    Section("Programes") { ForEach(shows) { s in
                        Button { page = 1; results = []; show = s } label: {
                            CatalogueRow(title: s.name, image: s.image, video: video)
                        }
                    } }
                }
                if show != nil { Button("‹ Resultats de la cerca") { page = 1; results = []; show = nil } }
                Section(show?.name ?? (query.isEmpty ? "Últims episodis" : "Resultats")) {
                    if let show, !show.summary.isEmpty { Text(show.summary).font(.subheadline) }
                    ForEach(results) { ep in Button { select(ep) } label: {
                        CatalogueRow(title: ep.name, source: ep.show, image: ep.image, video: ep.video)
                    } }
                    if loading { ProgressView() }
                    else if failed { Button("No s’ha pogut carregar. Torna-ho a provar") { retry += 1 } }
                    else if results.isEmpty { Text("Cap resultat per a aquesta cerca") }
                    else if more { Button("Més resultats") { page += 1 } }
                }
            }.navigationTitle("Catàleg").toolbar { Button("Tanca") { dismiss() } }
            .searchable(text: $query, prompt: "Programa o episodi")
            .onChange(of: query) { _ in page = 1; results = []; show = nil; shows = [] }
            .onChange(of: video) { _ in page = 1; results = []; show = nil; shows = [] }
            .task(id: "\(video):\(query)") {
                guard !query.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
                do {
                    try await Task.sleep(nanoseconds: 300_000_000)
                    let type = video ? "programestv" : "programesradio"
                    var url = URLComponents(string: "https://api.3cat.cat/cercador/\(type)")!
                    url.queryItems = ["_format":"json","items_pagina":"60","text":query].map { URLQueryItem(name:$0.key,value:$0.value) }
                    let data = try await Channel.json(url.url!)
                    let body = data["resposta"] as? [String:Any]
                    let rows = (body?["items"] as? [String:Any])?["item"] as? [[String:Any]] ?? []
                    let matches = rows.compactMap { row -> Show? in
                        guard let id = row["id"] as? Int, let name = row["titol"] as? String,
                              name.localizedStandardContains(query) else { return nil }
                        let summary = (row["entradeta"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        return Show(id: id, name: name, summary: summary.isEmpty ? row["entradeta_promo"] as? String ?? "" : summary,
                                    image: row.catalogueImage)
                    }
                    try Task.checkCancellation()
                    shows = matches.sorted { a,b in a.name.localizedCaseInsensitiveCompare(query) == .orderedSame && b.name.localizedCaseInsensitiveCompare(query) != .orderedSame }
                } catch { if !Task.isCancelled { shows = [] } }
            }
            .task(id: "\(show?.id ?? 0):\(video):\(page):\(retry):\(query)") {
                loading = true; failed = false
                do {
                    try await Task.sleep(nanoseconds: 300_000_000)
                    let kind = video ? "video" : "audio"
                    var url = URLComponents(string: "https://api.3cat.cat/cercador/\(kind)s")!
                    var params = ["_format":"json","items_pagina":"40","pagina":String(page)]
                    if let show { params[video ? "programatv_id" : "programaradio_id"] = String(show.id) }
                    else { params["text"] = query }
                    url.queryItems = params.map { URLQueryItem(name:$0.key,value:$0.value) }
                    let data = try await Channel.json(url.url!)
                    guard let body = data["resposta"] as? [String:Any],
                          let items = (body["items"] as? [String:Any])?["item"] as? [[String:Any]] else { throw URLError(.cannotParseResponse) }
                    let batch = items.compactMap { row -> Channel? in
                        guard let id = row["id"] as? Int, let title = row["titol"] as? String else { return nil }
                        return Channel(id:"\(kind):\(id)", name:title, video:video, show:row.episodeSource(selectedShow: show?.name),
                                       image: row.catalogueImage ?? show?.image)
                    }
                    try Task.checkCancellation()
                    func matches(_ ep: Channel) -> Bool { [ep.name,ep.show].contains { $0.localizedStandardContains(query) } }
                    let ranked = query.isEmpty ? batch : batch.filter(matches) + batch.filter { !matches($0) }
                    var seen = Set(page == 1 ? [] : results.map(\.id))
                    results = (page == 1 ? [] : results) + ranked.filter { seen.insert($0.id).inserted }
                    more = page < ((body["paginacio"] as? [String:Any])?["total_pagines"] as? Int ?? 1)
                    loading = false
                } catch { if !Task.isCancelled { failed = true; loading = false } }
            }
        }
    }
}
