"""Build a street graph for one bounding box out of a large OSM extract."""
import json, sys
from collections import defaultdict
sys.path.insert(0, "/tmp/graph")
from build_graph import HIGHWAYS, access, speed_class, haversine, add_edge, contract, serialise
import osmium

S, W, N, E = (float(v) for v in sys.argv[3].split(","))


class Nodes(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.coords = {}

    def node(self, n):
        if S <= n.location.lat <= N and W <= n.location.lon <= E:
            self.coords[n.id] = (n.location.lat, n.location.lon)


class Ways(osmium.SimpleHandler):
    def __init__(self, inside):
        super().__init__()
        self.inside = inside
        self.ways = []

    def way(self, w):
        tags = {t.k: t.v for t in w.tags}
        highway = tags.get("highway")
        if highway not in HIGHWAYS:
            return
        refs = [n.ref for n in w.nodes]
        if any(r in self.inside for r in refs):
            self.ways.append((highway, tags, refs))


def main(path, out):
    nodes = Nodes()
    nodes.apply_file(path, locations=False)
    coords = nodes.coords
    print("nodes in box", len(coords), flush=True)
    ways = Ways(coords)
    ways.apply_file(path, locations=False)
    print("ways", len(ways.ways), flush=True)
    directed = defaultdict(dict)
    for highway, tags, refs in ways.ways:
        walk, drive = access(tags, highway)
        if not (walk or drive):
            continue
        cls = speed_class(highway)
        oneway = tags.get("oneway") in ("yes", "1", "true") or tags.get("junction") == "roundabout"
        reverse = tags.get("oneway") == "-1"
        for a, b in zip(refs, refs[1:]):
            if a not in coords or b not in coords or a == b:
                continue
            dist = haversine(coords[a], coords[b])
            if dist <= 0:
                continue
            if not reverse:
                add_edge(directed, a, b, dist, walk, drive, cls)
            if not oneway:
                add_edge(directed, b, a, dist, walk, drive, cls)
            elif reverse:
                add_edge(directed, b, a, dist, walk, drive, cls)
    print("raw edges", sum(len(t) for t in directed.values()), flush=True)
    directed = contract(coords, directed)
    payload = serialise(coords, directed)
    json.dump(payload, open(out, "w"), separators=(",", ":"))
    print("kept nodes", len(payload["nodes"]), "edges", len(payload["edges"]), flush=True)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
