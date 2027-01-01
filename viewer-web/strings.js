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
