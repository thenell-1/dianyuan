import SwiftUI

// MARK: - HSL 颜色工具
/// 与 Android 端 `Color.hsl(h, s, l)` 口径一致的 HSL 转 Color（h: 0~360, s/l: 0~1）
func hsl(_ h: Double, _ s: Double, _ l: Double, opacity: Double = 1) -> Color {
    let hue = ((h.truncatingRemainder(dividingBy: 360)) + 360).truncatingRemainder(dividingBy: 360)
    let sat = min(max(s, 0), 1)
    let lum = min(max(l, 0), 1)
    let c = (1 - abs(2 * lum - 1)) * sat
    let x = c * (1 - abs((hue / 60).truncatingRemainder(dividingBy: 2) - 1))
    let m = lum - c / 2
    var r = 0.0, g = 0.0, b = 0.0
    switch hue / 60 {
    case 0..<1: r = c; g = x; b = 0
    case 1..<2: r = x; g = c; b = 0
    case 2..<3: r = 0; g = c; b = x
    case 3..<4: r = 0; g = x; b = c
    case 4..<5: r = x; g = 0; b = c
    default:    r = c; g = 0; b = x
    }
    return Color(.sRGB, red: r + m, green: g + m, blue: b + m, opacity: opacity)
}

// MARK: - 柔釉皮肤
/// 一套「柔釉」皮肤：只声明画布色相与强调色相，其余层级色按固定明度阶梯派生。
struct SkinSpec: Identifiable, Equatable {
    let id: String
    let name: String
    /// 画布色相（背景、卡片、玻璃底）
    let hue: Double
    /// 强调色相（按钮、选中态、进度）
    let accentHue: Double
    /// 画布饱和度系数，越小越接近月白那种极淡的釉色
    let canvasSat: Double

    init(_ id: String, _ name: String, _ hue: Double, _ accentHue: Double? = nil, canvasSat: Double = 1) {
        self.id = id
        self.name = name
        self.hue = hue
        self.accentHue = accentHue ?? hue
        self.canvasSat = canvasSat
    }
}

enum Skins {
    /// 12 套柔釉皮肤；首项为默认「海盐薄荷」
    static let all: [SkinSpec] = [
        SkinSpec("salt-mint", "海盐薄荷", 168, 172),
        SkinSpec("sakura", "樱花奶油", 340, 344),
        SkinSpec("matcha", "抹茶拿铁", 108, 142),
        SkinSpec("haze-blue", "雾霾蓝", 212, 214),
        SkinSpec("caramel", "焦糖布丁", 32, 26),
        SkinSpec("grape", "葡萄气泡", 268, 272),
        SkinSpec("peach", "蜜桃乌龙", 12, 8),
        SkinSpec("pine", "松林夜色", 150, 152),
        SkinSpec("moon", "月白", 220, 210, canvasSat: 0.34),
        SkinSpec("celadon", "青瓷", 186, 190),
        SkinSpec("sunset", "落日橘", 22, 18),
        SkinSpec("ink-jade", "墨玉", 200, 205, canvasSat: 0.7),
    ]

    static let `default`: SkinSpec = all[0]

    static func of(_ id: String?) -> SkinSpec {
        guard let id else { return `default` }
        return all.first { $0.id == id } ?? `default`
    }
}

// MARK: - 主题管理
/// 全局主题状态：皮肤 + 深浅色。颜色全部按需派生，切换皮肤后视图自动重绘。
final class ThemeManager: ObservableObject {
    private static let skinKey = "dianyuan.skin.id"

    @Published var skinID: String {
        didSet { UserDefaults.standard.set(skinID, forKey: Self.skinKey) }
    }

    @Published var isDark: Bool {
        didSet { UserDefaults.standard.set(isDark, forKey: "dianyuan.theme.dark") }
    }

    init() {
        skinID = UserDefaults.standard.string(forKey: Self.skinKey) ?? Skins.default.id
        isDark = UserDefaults.standard.bool(forKey: "dianyuan.theme.dark")
    }

    var skin: SkinSpec { Skins.of(skinID) }

    private var sat: Double { skin.canvasSat }

    // MARK: 画布 / 卡片

    /// 柔釉画布渐变：浅色像上一层薄釉，深色像磨砂玻璃背光
    var backgroundGradient: LinearGradient {
        let h = skin.hue
        let stops: [Color] = isDark
            ? [hsl(h, 0.16 * sat + 0.04, 0.13),
               hsl(h, 0.18 * sat + 0.05, 0.07),
               hsl(h, 0.15 * sat + 0.04, 0.16)]
            : [hsl(h, 0.46 * sat, 0.97),
               hsl(h, 0.52 * sat, 0.905),
               hsl(h, 0.44 * sat, 0.985),
               hsl(h, 0.50 * sat, 0.915)]
        return LinearGradient(colors: stops, startPoint: .topLeading, endPoint: .bottomTrailing)
    }

    var bg: Color {
        isDark ? hsl(skin.hue, 0.18 * sat + 0.04, 0.07) : hsl(skin.hue, 0.42 * sat, 0.96)
    }

    var card: Color {
        isDark ? hsl(skin.hue, 0.14 * sat + 0.03, 0.13) : hsl(skin.hue, 0.30 * sat, 0.995)
    }

    var hairline: Color {
        isDark ? Color.white.opacity(0.14) : hsl(skin.hue, 0.26 * sat, 0.87)
    }

    // MARK: 文字（对应 iOS 语义色 label / secondary / tertiary）

    var inkDark: Color {
        isDark ? hsl(skin.hue, 0.16 * sat, 0.96) : hsl(skin.hue, 0.30 * sat, 0.12)
    }

    var inkMid: Color {
        isDark ? hsl(skin.hue, 0.13 * sat, 0.84) : hsl(skin.hue, 0.20 * sat, 0.30)
    }

    var inkGray: Color {
        isDark ? hsl(skin.hue, 0.12 * sat, 0.68) : hsl(skin.hue, 0.16 * sat, 0.42)
    }

    // MARK: 强调色

    var brand: Color {
        isDark ? hsl(skin.accentHue, 0.78, 0.73) : hsl(skin.accentHue, 0.66, 0.44)
    }

    var brandSoft: Color {
        isDark ? hsl(skin.accentHue, 0.30, 0.21) : hsl(skin.accentHue, 0.70, 0.92)
    }

    /// 警示色（不及格、删除类提示）：系统红在柔釉底上偏灰，换成同画布的暖红
    var danger: Color {
        isDark ? hsl(2, 0.62, 0.66) : hsl(2, 0.68, 0.47)
    }

    // MARK: 玻璃材质分层

    var glassSurface: Color {
        isDark ? hsl(skin.hue, 0.16 * sat + 0.04, 0.15, opacity: 0.86) : Color.white.opacity(0.65)
    }

    var glassElevated: Color {
        isDark ? hsl(skin.hue, 0.14 * sat + 0.04, 0.18) : Color.white.opacity(0.88)
    }

    var glassSelected: Color {
        isDark ? hsl(skin.accentHue, 0.30, 0.28) : hsl(skin.accentHue, 0.62, 0.90)
    }

    var glassEdge: Color {
        isDark ? Color.white.opacity(0.18) : Color.white.opacity(0.86)
    }

    var sheet: Color {
        isDark ? hsl(skin.hue, 0.14 * sat + 0.03, 0.16, opacity: 0.97) : Color.white.opacity(0.97)
    }
}

// MARK: - 课程配色（马卡龙：淡色底 + 同色系深色字）
struct CoursePalette: Equatable {
    let container: Color
    let title: Color
    let body: Color
    let dot: Color
}

enum CourseColors {
    private static func macaron(_ h: Double) -> CoursePalette {
        CoursePalette(
            container: hsl(h, 0.57, 0.91),
            title: hsl(h, 0.33, 0.22),
            body: hsl(h, 0.23, 0.36),
            dot: hsl(h, 0.69, 0.60)
        )
    }

    static let palettes: [CoursePalette] =
        [212.0, 153, 27, 257, 337, 185, 45, 226, 112, 293, 3, 172].map(macaron)

    /// 按索引取色（星期图例、环形图等固定顺序场景）
    static func at(_ index: Int) -> CoursePalette {
        let n = palettes.count
        let idx = ((index % n) + n) % n
        return palettes[idx]
    }

    /// 为一批课程名分配互不相同的颜色（≤12 门绝不撞色，超出按名排序循环）
    static func map(for names: [String]) -> [String: CoursePalette] {
        var result: [String: CoursePalette] = [:]
        for (i, name) in Array(Set(names)).sorted().enumerated() {
            result[name] = at(i)
        }
        return result
    }

    /// 单课程稳定取色
    static func forName(_ name: String) -> CoursePalette {
        var hash = 5381
        for u in name.unicodeScalars { hash = ((hash << 5) &+ hash) &+ Int(u.value) }
        return at(abs(hash))
    }
}
