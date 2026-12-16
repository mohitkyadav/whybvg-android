#!/usr/bin/env python3
"""Regenerate app/src/main/assets/map_dark.json: the dark map.

OpenFreeMap's own "dark" style is nearly black and draws roads and buildings
over our train lines. This is its light "positron" style (the app's light map)
in dark greys instead, so both modes show the same map. Tiles, fonts and
attribution stay OpenFreeMap's (OpenMapTiles, OpenStreetMap data).

Run:  python3 scripts/build-dark-map.py
"""
import json, os, sys, urllib.request

URL = "https://tiles.openfreemap.org/styles/positron"
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "map_dark.json")

LAND, WATER, EDGE = "#303237", "#20303E", "#3B3E44"
# layer id -> its fill or line colour
COLOURS = {
    "background": LAND, "road_area_pier": LAND, "road_pier": LAND,
    "park": "#2E3A32", "landcover_wood": "#2E3A32",
    "landcover_ice_shelf": LAND, "landcover_glacier": LAND, "landuse_residential": "#333539",
    "water": WATER, "waterway": "#283A49", "building": "#3A3C42",
    "aeroway-taxiway": "#43464D", "aeroway-runway-casing": "#43464D", "aeroway-area": "#3A3C42", "aeroway-runway": "#3D4046",
    "highway_path": "#40434A", "highway_minor": "#484B53",
    "highway_major_casing": EDGE, "highway_major_inner": "#555961", "highway_major_subtle": "#484B53",
    "tunnel_motorway_casing": EDGE, "tunnel_motorway_inner": "#484B53",
    "highway_motorway_casing": EDGE, "highway_motorway_inner": "#5F636D", "highway_motorway_subtle": "#484B53",
    "highway_motorway_bridge_casing": EDGE, "highway_motorway_bridge_inner": "#5F636D",
    **{r: "#51545C" for r in ("railway", "railway_transit", "railway_service")},
    **{r + "_dashline": "#36383E" for r in ("railway", "railway_transit", "railway_service")},
    "boundary_2": "#6B6F78", "boundary_3": "#6B6F78", "boundary_disputed": "#6B6F78",
}


def label_colours(layer_id):
    if layer_id.startswith("water"):
        return "#7F9BB3", WATER
    if layer_id.startswith(("highway", "road")):
        return "#A3A7B0", "#2A2C31"
    return "#CDD0D6", "#1F2124"


def main():
    # the server refuses Python's default client name
    request = urllib.request.Request(URL, headers={"User-Agent": "map-style-script"})
    with urllib.request.urlopen(request, timeout=30) as r:
        style = json.load(r)
    for layer in style["layers"]:
        kind, name, paint = layer["type"], layer["id"], layer.setdefault("paint", {})
        if kind == "symbol":
            paint["text-color"], paint["text-halo-color"] = label_colours(name)
            paint.setdefault("text-halo-width", 1)
            if "shield" in name:  # white road-number signs: keep just the number
                layer["layout"].pop("icon-image", None)
        elif name not in COLOURS:
            sys.exit(f"new layer {name!r} in the style: give it a colour")
        else:
            paint[f"{kind}-color"] = COLOURS[name]
            if "fill-outline-color" in paint:
                paint["fill-outline-color"] = "#45484F"
    style["name"] = "whybvg dark"
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(style, f, separators=(",", ":"))
    print(f"wrote {os.path.normpath(OUT)}: {len(style['layers'])} layers, {os.path.getsize(OUT) // 1024} KB")


if __name__ == "__main__":
    main()
