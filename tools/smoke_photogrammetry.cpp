// Synthetic multi-view reconstruction with known intrinsics. No location or
// image data from a device is required. Run with a fresh output directory.
#include "core.hpp"
#include <opencv2/opencv.hpp>
#include <filesystem>
#include <iostream>
#include <set>

int main(int argc, char** argv) {
    if (argc != 2 || std::filesystem::exists(argv[1])) {
        std::cerr << "Expected a new output directory\n";
        return 2;
    }
    namespace fs = std::filesystem;
    const fs::path root(argv[1]);
    fs::create_directories(root / "images");
    cv::setNumThreads(2);
    cv::RNG random(412);
    // Four distinct depth planes viewed from a 3 x 3 grid of camera positions.
    std::vector<cv::Mat> layers;
    for (int layer = 0; layer < 4; ++layer) {
        cv::Mat image(1000, 1200, CV_8UC3);
        random.fill(image, cv::RNG::UNIFORM, 0, 255);
        cv::GaussianBlur(image, image, {5, 5}, 1.1);
        for (int i = 0; i < 4200; ++i) {
            cv::circle(image, {random.uniform(0, 1200), random.uniform(0, 1000)},
                       random.uniform(2, 12), cv::Scalar(random.uniform(0, 255),
                       random.uniform(0, 255), random.uniform(0, 255)), -1, cv::LINE_AA);
        }
        layers.push_back(image);
    }
    parallax::Options options;
    options.featureMaxSide = 800;
    options.maxFeatures = 2000;
    options.denseMaxSide = 480;
    options.meshTextureSize = 1024;
    options.exportOrthophoto = options.exportDsm = options.aerialScene = true;
    options.exportGaussianSplatFallback = options.exportUndistortedColmap = true;
    parallax::Reconstructor pipeline(options);
    parallax::CameraModel camera;
    camera.width = 800;
    camera.height = 600;
    camera.fx = camera.fy = 750;
    camera.cx = 400;
    camera.cy = 300;
    camera.calibrated = true;
    pipeline.addCamera(camera);
    for (int i = 0; i < 9; ++i) {
        const int x = i % 3 - 1;
        const int y = i / 3 - 1;
        cv::Mat frame(600, 800, CV_8UC3);
        for (int j = 0; j < 4; ++j) {
            const int step = 40 + 14 * j;
            const cv::Rect region = j == 0 ? cv::Rect(0, 0, 800, 600) :
                cv::Rect(85 + (j - 1) * 210 - x * step, 90 + (j % 2) * 180 - y * step, 180, 195);
            layers[j](region + cv::Point(200 + x * step, 200 + y * step)).copyTo(frame(region));
        }
        parallax::ImageInput image;
        image.path = (root / "images" / ("frame" + std::to_string(i) + ".png")).string();
        if (!cv::imwrite(image.path, frame)) return 3;
        image.hasGps = true;
        image.alt = 30;
        image.lat = 10.0 - y * 0.5 / 110608.0;
        image.lon = 20.0 + x * 0.5 / 109639.0;
        pipeline.addImage(image);
    }
    std::set<std::string> stages;
    auto result = pipeline.run((root / "output").string(), (root / "images").string(),
        [&](const std::string& stage, float) {
            if (stages.insert(stage).second) std::cout << stage << '\n';
            return true;
        });
    std::cout << parallax::resultToJson(result) << '\n';
    return result.ok && result.imagesRegistered >= 6 && result.hasMeshGlb &&
        result.hasPointCloud && result.hasColmapDataset && result.hasGaussianSplat &&
        result.hasDsm && result.hasOrthophoto && result.georeferenced ? 0 : 1;
}
