//
//  PhotosPackageTests.swift
//  Inly · Тесты устройств
//
//  Что делает: снимок фото из книги C-0043 — кадры photos/photo, отбор по пределу, отпечаток не зависит от порядка.
//  Связи: PhotosPackage; пара на Kotlin — PhotosPackageTest.
//

import XCTest
@testable import GlassesVoice

/// Тесты снимка фото из книги.
final class PhotosPackageTests: XCTestCase {
    /// Кадры снимка: заголовок photos, затем photo с байтами; большое и пустое не уходит.
    func testWriteFrames() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("photos-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: url) }
        try PhotosPackage.write(["AA": Data([1, 2, 3]), "bb": Data(count: PhotosPackage.photoLimit + 1), "cc": Data()], to: url)
        let data = try Data(contentsOf: url)
        var offset = 0
        func next() throws -> ([String: Any], Data) {
            let length = Int(data[offset..<offset + 4].reduce(0) { $0 << 8 | UInt32($1) })
            offset += 4
            let header = try XCTUnwrap(JSONSerialization.jsonObject(with: data[offset..<offset + length]) as? [String: Any])
            offset += length
            let size = header["size"] as? Int ?? 0
            let body = data[offset..<offset + size]
            offset += size
            return (header, Data(body))
        }
        XCTAssertEqual(try next().0["type"] as? String, "photos")
        let (photo, body) = try next()
        XCTAssertEqual(photo["contact_id"] as? String, "aa")
        XCTAssertEqual(body, Data([1, 2, 3]))
        XCTAssertEqual(offset, data.count)
    }

    /// Отпечаток: порядок не важен, байты важны.
    func testDigest() {
        let one = PhotosPackage.digest(["a": Data([1]), "b": Data([2])])
        XCTAssertEqual(one, PhotosPackage.digest(["b": Data([2]), "a": Data([1])]))
        XCTAssertNotEqual(one, PhotosPackage.digest(["a": Data([1]), "b": Data([3])]))
    }
}
