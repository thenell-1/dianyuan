import Foundation

/// 本地存储封装，对标 Android 的 DataStore / files 目录。
/// - 标量与小体积 Codable：UserDefaults（对标 DataStore Preferences）
/// - 大体积数据（课表缓存等）：Documents 目录下的 JSON 文件
enum AppStorage {
    static let defaults = UserDefaults.standard

    static var documentsDir: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    }

    private static let encoder: JSONEncoder = {
        let e = JSONEncoder()
        e.outputFormatting = [.sortedKeys]
        return e
    }()

    private static let decoder = JSONDecoder()

    // MARK: - UserDefaults 标量

    static func bool(forKey key: String, default value: Bool = false) -> Bool {
        defaults.object(forKey: key) as? Bool ?? value
    }
    static func set(_ value: Bool, forKey key: String) { defaults.set(value, forKey: key) }

    static func int(forKey key: String, default value: Int = 0) -> Int {
        defaults.object(forKey: key) as? Int ?? value
    }
    static func set(_ value: Int, forKey key: String) { defaults.set(value, forKey: key) }

    static func string(forKey key: String, default value: String = "") -> String {
        defaults.string(forKey: key) ?? value
    }
    static func set(_ value: String, forKey key: String) { defaults.set(value, forKey: key) }

    static func double(forKey key: String, default value: Double = 0) -> Double {
        defaults.object(forKey: key) as? Double ?? value
    }
    static func set(_ value: Double, forKey key: String) { defaults.set(value, forKey: key) }

    // MARK: - UserDefaults Codable（小体积）

    static func load<T: Decodable>(_ type: T.Type, forKey key: String) -> T? {
        guard let data = defaults.data(forKey: key) else { return nil }
        return try? decoder.decode(T.self, from: data)
    }

    static func save<T: Encodable>(_ value: T, forKey key: String) {
        if let data = try? encoder.encode(value) {
            defaults.set(data, forKey: key)
        }
    }

    // MARK: - 文件存储（大体积）

    private static func fileURL(_ filename: String) -> URL {
        documentsDir.appendingPathComponent(filename)
    }

    static func loadFile<T: Decodable>(_ type: T.Type, filename: String) -> T? {
        let url = fileURL(filename)
        guard FileManager.default.fileExists(atPath: url.path),
              let data = try? Data(contentsOf: url) else { return nil }
        return try? decoder.decode(T.self, from: data)
    }

    @discardableResult
    static func saveFile<T: Encodable>(_ value: T, filename: String) -> Bool {
        let url = fileURL(filename)
        guard let data = try? encoder.encode(value) else { return false }
        do {
            try data.write(to: url, options: .atomic)
            return true
        } catch {
            return false
        }
    }

    static func removeFile(filename: String) {
        let url = fileURL(filename)
        try? FileManager.default.removeItem(at: url)
    }
}
