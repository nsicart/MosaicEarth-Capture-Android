// User-visible text of the viewer. Every language must define the same keys as `ca`.
const translations = {
    ca: {
        page_title: "Visor 3D & Geoespacial · MosaicEarth Capture",
        viewer_label: "Visor 3D i Geoespacial",
        reset_view: "Centra vista",
        loading: "Carregant l’actiu 3D / geoespacial…",
        loading_mesh: "Carregant malla 3D texturitzada (.glb)…",
        loading_points: "Carregant núvol de punts 3D (.ply)…",
        loading_raster: "Carregant capa ràster GeoTIFF…",
        loading_gaussian: "Carregant el model 3D Gaussian Splat…",
        grid: "Graella",
        wireframe: "Filferro",
        points_smaller: "Punts −",
        points_larger: "Punts +",
        rotate_axis: "Gira eix",
        tag_mesh: "MALLA 3D",
        tag_points: "NÚVOL PLY",
        tag_dsm: "MDS GEOTIFF",
        tag_orthophoto: "ORTOFOTO GEOTIFF",
        mesh_stats: "{0} tris · {1} vèrtexs",
        point_stats: "{0} punts",
        error_render: "L’actiu no es pot renderitzar al visor mòbil. Pots exportar-lo o pujar-lo a MosaicEarth.",
        error_show: "L’actiu no s’ha pogut mostrar al visor mòbil{0}.",
        error_webgl_lost: "Context WebGL perdut per límit de memòria gràfica.",
        error_read_glb: "No s'ha pogut llegir el fitxer GLB ({0})",
        error_empty_glb: "Fitxer GLB buit",
        error_read_ply: "No s'ha pogut llegir el núvol PLY ({0})",
        error_empty_ply: "Núvol PLY buit",
        error_read_gaussian: "No s'ha pogut llegir el fitxer Gaussian",
    },
    en: {
        page_title: "3D & Geospatial Viewer · MosaicEarth Capture",
        viewer_label: "3D and geospatial viewer",
        reset_view: "Center view",
        loading: "Loading the 3D / geospatial asset…",
        loading_mesh: "Loading textured 3D mesh (.glb)…",
        loading_points: "Loading 3D point cloud (.ply)…",
        loading_raster: "Loading GeoTIFF raster layer…",
        loading_gaussian: "Loading the 3D Gaussian Splat model…",
        grid: "Grid",
        wireframe: "Wireframe",
        points_smaller: "Points −",
        points_larger: "Points +",
        rotate_axis: "Flip axis",
        tag_mesh: "3D MESH",
        tag_points: "PLY CLOUD",
        tag_dsm: "GEOTIFF DSM",
        tag_orthophoto: "GEOTIFF ORTHOPHOTO",
        mesh_stats: "{0} tris · {1} vertices",
        point_stats: "{0} points",
        error_render: "The asset cannot be rendered in the mobile viewer. You can export it or upload it to MosaicEarth.",
        error_show: "The asset could not be shown in the mobile viewer{0}.",
        error_webgl_lost: "WebGL context lost because graphics memory ran out.",
        error_read_glb: "Could not read the GLB file ({0})",
        error_empty_glb: "Empty GLB file",
        error_read_ply: "Could not read the PLY cloud ({0})",
        error_empty_ply: "Empty PLY cloud",
        error_read_gaussian: "Could not read the Gaussian file",
    },
    pl: {
        page_title: "Przeglądarka 3D i geoprzestrzenna · MosaicEarth Capture",
        viewer_label: "Przeglądarka 3D i geoprzestrzenna",
        reset_view: "Wyśrodkuj",
        loading: "Wczytywanie zasobu 3D / geoprzestrzennego…",
        loading_mesh: "Wczytywanie teksturowanej siatki 3D (.glb)…",
        loading_points: "Wczytywanie chmury punktów 3D (.ply)…",
        loading_raster: "Wczytywanie warstwy rastrowej GeoTIFF…",
        loading_gaussian: "Wczytywanie modelu 3D Gaussian Splat…",
        grid: "Siatka",
        wireframe: "Krawędzie",
        points_smaller: "Punkty −",
        points_larger: "Punkty +",
        rotate_axis: "Obróć oś",
        tag_mesh: "SIATKA 3D",
        tag_points: "CHMURA PLY",
        tag_dsm: "NMPT GEOTIFF",
        tag_orthophoto: "ORTOFOTOMAPA GEOTIFF",
        mesh_stats: "trójkąty: {0} · wierzchołki: {1}",
        point_stats: "punkty: {0}",
        error_render: "Nie można wyświetlić zasobu w przeglądarce mobilnej. Możesz go wyeksportować lub przesłać do MosaicEarth.",
        error_show: "Nie udało się wyświetlić zasobu w przeglądarce mobilnej{0}.",
        error_webgl_lost: "Utracono kontekst WebGL z powodu braku pamięci graficznej.",
        error_read_glb: "Nie udało się odczytać pliku GLB ({0})",
        error_empty_glb: "Pusty plik GLB",
        error_read_ply: "Nie udało się odczytać chmury PLY ({0})",
        error_empty_ply: "Pusta chmura PLY",
        error_read_gaussian: "Nie udało się odczytać pliku Gaussian",
    },
};

const requested = new URLSearchParams(location.search).get("lang");
const language = Object.hasOwn(translations, requested) ? requested : "ca";

export function t(key, ...args) {
    const text = translations[language][key];
    return text.replace(/\{(\d+)\}/g, (_, index) => String(args[index]));
}

export function localizePage() {
    document.documentElement.lang = language;
    document.title = t("page_title");
    document.querySelector("main").setAttribute("aria-label", t("viewer_label"));
    document.getElementById("reset").textContent = t("reset_view");
    document.getElementById("status").textContent = t("loading");
}
