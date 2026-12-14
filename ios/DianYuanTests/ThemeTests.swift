import XCTest
@testable import DianYuan

final class ThemeTests: XCTestCase {
    /// 皮肤表应为 12 套，且默认项为海盐薄荷
    func testSkinCatalog() {
        XCTAssertEqual(Skins.all.count, 12)
        XCTAssertEqual(Skins.default.id, "salt-mint")
        XCTAssertEqual(Skins.default.name, "海盐薄荷")
    }

    /// 未知 id 应回退到默认皮肤
    func testUnknownSkinFallsBack() {
        XCTAssertEqual(Skins.of("not-exist").id, "salt-mint")
        XCTAssertEqual(Skins.of(nil).id, "salt-mint")
    }

    /// 课程配色按索引循环取色，不应越界
    func testCourseColorIndexWraps() {
        XCTAssertEqual(CourseColors.at(0), CourseColors.at(12))
        XCTAssertEqual(CourseColors.at(-1), CourseColors.palettes[11])
    }

    /// 同名课程多次取色应稳定一致
    func testCourseColorStable() {
        XCTAssertEqual(CourseColors.forName("高等数学"), CourseColors.forName("高等数学"))
    }
}
