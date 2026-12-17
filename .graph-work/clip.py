"""Keep only the streets near the given stations."""
import json, math, sys

def hav(lat1, lon1, lat2, lon2):
    p = math.pi / 180
    dlat = (lat2 - lat1) * p
    dlon = (lon2 - lon1) * p
    h = math.sin(dlat/2)**2 + math.cos(lat1*p)*math.cos(lat2*p)*math.sin(dlon/2)**2
    return 2 * 6371000 * math.asin(math.sqrt(h))

def main(src, dst, centres, radius_km):
    data = json.load(open(src))
    keep = []
    for lat, lon in data["nodes"]:
        if any(hav(lat, lon, c[0], c[1]) <= radius_km*1000 for c in centres):
            keep.append(True)
        else:
            keep.append(False)
    remap = {}
    nodes = []
    for i, ok in enumerate(keep):
        if ok:
            remap[i] = len(nodes)
            nodes.append(data["nodes"][i])
    edges = []
    for u, v, d, f in data["edges"]:
        if u in remap and v in remap:
            edges.append([remap[u], remap[v], d, f])
    out = {"nodes": nodes, "edges": edges}
    json.dump(out, open(dst, "w"), separators=(",", ":"))
    print(dst, "nodes", len(nodes), "edges", len(edges))

if __name__ == "__main__":
    centres = [tuple(float(x) for x in pair.split(",")) for pair in sys.argv[3].split(";")]
    main(sys.argv[1], sys.argv[2], centres, float(sys.argv[4]))
