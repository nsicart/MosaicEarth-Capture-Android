"""Exercise the packaged viewer with local synthetic assets, no network or account."""
import argparse
import gzip
import math
import struct
from pathlib import Path
from playwright.sync_api import sync_playwright

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets/viewer"
HOST = "https://appassets.androidplatform.net"


def make_gaussians(folder):
    # A colorful closed curve, serialized in fixed-stride SPLAT and SPZ v2.
    count = 1024
    splat = bytearray()
    positions = bytearray()
    for i in range(count):
        t = i * 2 * math.pi / count
        xyz = math.cos(t), math.sin(t), 0.2 * math.sin(5 * t)
        splat += struct.pack("<6f8B", *xyz, .04, .04, .04, 180, 200, 60, 255, 255, 128, 128, 128)
        for x in xyz:
            positions += int(x * 4096).to_bytes(3, "little", signed=True)
    (folder / "ring.splat").write_bytes(splat)
    header = struct.pack("<III4B", 0x5053474E, 2, count, 0, 12, 0, 0)
    data = header + positions + bytes([255]) * count + bytes([155, 161, 117]) * count
    data += bytes([109]) * count * 3 + bytes([128]) * count * 3
    (folder / "ring.spz").write_bytes(gzip.compress(data, mtime=0))


def check(browser, folder, filename, role, language, expected):
    page = browser.new_page(viewport={"width": 420, "height": 680}, offline=True)
    model = folder / filename
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))

    def local(route):
        url = route.request.url.split("?")[0]
        if url.startswith(HOST + "/assets/viewer/"):
            route.fulfill(path=ASSETS / url.rsplit("/", 1)[1])
        elif url == HOST + "/model/scene" + model.suffix:
            route.fulfill(path=model, content_type="application/octet-stream")
        elif url == HOST + "/model/preview.png" and model.with_suffix(".preview.png").is_file():
            route.fulfill(path=model.with_suffix(".preview.png"))
        else:
            route.fulfill(status=404, body="")

    page.route("**/*", local)
    fmt = model.suffix[1:]
    page.goto(f"{HOST}/assets/viewer/index.html?format={fmt}&role={role}&lang={language}")
    page.locator("body[data-viewer]").wait_for(timeout=90000)
    body = page.locator("body")
    normal = role != "unsupported"
    assert not errors, errors
    if normal:
        assert body.get_attribute("data-viewer") == "ready", page.locator("#status").inner_text()
        page.locator("canvas").first.wait_for(state="visible")
        page.evaluate("window.initialCanvas = document.querySelector('canvas')")
        page.locator("#reset").click()
        page.locator("#reset:enabled").wait_for(timeout=30000)
    else:
        assert body.get_attribute("data-viewer") == "error"
    for tag in (language, "en", "zh-CN", "zh-TW", language):
        if tag != language or tag == "zh-CN":
            page.evaluate("(tag) => window.setViewerLanguage(tag)", tag)
        elif page.locator("html").get_attribute("lang") != language:
            page.evaluate("(tag) => window.setViewerLanguage(tag)", tag)
        cn = tag == "zh-CN"
        assert page.locator("html").get_attribute("lang") == ("zh-CN" if cn else "en")
        assert page.locator("#reset").inner_text() == ("视图居中" if cn else "Center view")
        assert ("查看器" if cn else "viewer") in page.title()
        text = page.locator("#stats" if normal else "#status").inner_text()
        assert expected[int(cn)] in text, (filename, text)
        if normal:
            assert page.evaluate("window.initialCanvas === document.querySelector('canvas')")
            assert page.locator("#reset").is_enabled()
    assert not errors, errors
    page.close()
    print(filename, language, "offline render" if normal else "error handling", "and live language changes OK", flush=True)


def main():
    cli = argparse.ArgumentParser()
    cli.add_argument("folder", type=Path, help="output from smoke_photogrammetry.cpp")
    args = cli.parse_args()
    make_gaussians(args.folder)
    cases = [
        ("bad.xyz", "unsupported", ("Unsupported", "不支持")),
        ("textured_mesh.glb", "mesh", ("3D mesh", "网格模型")),
        ("point_cloud.ply", "pointcloud", ("point cloud", "点云")),
        ("orthophoto.tif", "orthophoto", ("orthophoto", "正射影像")),
        ("dsm.tif", "dsm", ("DSM", "表面模型")),
        ("gaussian_splat.ply", "gaussian", ("Splats", "高斯基元")),
        ("ring.splat", "gaussian", ("Splats", "高斯基元")),
        ("ring.spz", "gaussian", ("Splats", "高斯基元")),
    ]
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(args=["--use-gl=angle", "--use-angle=gl", "--ignore-gpu-blocklist",
                                                   "--disable-gpu-watchdog", "--disable-dev-shm-usage"])
        try:
            for filename, role, expected in cases:
                for language in ("en", "zh-CN"):
                    check(browser, args.folder, filename, role, language, expected)
        finally:
            browser.close()


if __name__ == "__main__":
    main()
