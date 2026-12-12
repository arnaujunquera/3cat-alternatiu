import SwiftUI

typealias CatalogueRecord = [String: Any]

extension Dictionary where Key == String, Value == Any {
    private func rows(_ group: String, _ child: String) -> [CatalogueRecord] {
        self[group] as? [CatalogueRecord] ?? (self[group] as? CatalogueRecord)?[child] as? [CatalogueRecord] ?? []
    }

    var catalogueImage: URL? {
        var best: (url: URL, score: Int)?
        for image in rows("imatges", "imatge") {
            guard let address = image["text"] as? String, let url = URL(string: address),
                  url.scheme == "https", url.host != nil, url.user == nil else { continue }
            let size = (image["mida"] as? String ?? "").components(separatedBy: "_")[0]
            var score = ["KEYVIDEO", "IMATGE", "IMATGE_169"].contains(image["rel_name"] as? String ?? "") ? 4 : 0
            if ["320x180", "326x184", "312x180"].contains(size) { score += 2 }
            else if ["670x378", "426x240", "200x113"].contains(size) { score += 1 }
            if score > (best?.score ?? -1) { best = (url, score) }
        }
        return best?.url
    }

    func episodeSource(selectedShow: String?) -> String {
        func primary(_ records: [CatalogueRecord]) -> CatalogueRecord? {
            records.first { $0["main"] as? Bool == true } ?? records.first
        }
        let programme = primary(rows("programes", "programa"))
        for name in [programme?["titol"] as? String, programme?["desc"] as? String, selectedShow] {
            if let name, !name.isEmpty { return name }
        }
        if let name = primary(rows("canals", "canal"))?["desc"] as? String, !name.isEmpty { return "Canal · " + name }
        return ""
    }
}

struct CatalogueRow: View {
    let title: String
    var source = ""
    let image: URL?
    let video: Bool
    var progress: String?

    var body: some View {
        HStack(spacing: 12) {
            AsyncImage(url: image) { phase in
                if let picture = phase.image {
                    picture.resizable().scaledToFill()
                } else {
                    Image(systemName: video ? "tv" : "radio").foregroundStyle(.secondary)
                }
            }
            .frame(width: 88, height: 52)
            .background(Color(uiColor: .secondarySystemFill))
            .clipShape(RoundedRectangle(cornerRadius: 8))
            .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 3) {
                if !source.isEmpty { Text(source).font(.caption.weight(.semibold)).foregroundStyle(.secondary) }
                Text(title).foregroundStyle(.primary)
                if let progress { Text(progress).font(.caption).foregroundStyle(.secondary) }
            }
        }.frame(maxWidth: .infinity, alignment: .leading).contentShape(Rectangle())
    }
}
