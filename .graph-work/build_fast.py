"""Build the site's street graph from an OSM extract with pyosmium (build time only)."""
import json, sys
from collections import defaultdict
sys.path.insert(0, "/tmp/graph")
from build_graph import HIGHWAYS, access, speed_class, haversine, add_edge, contract, serialise
import osmium


class WayCollector(osmium.SimpleHandler):
    def __init__(self):
        super().__init__()
        self.ways = []
        self.needed = set()

    def way(self, w):
        tags = {t.k: t.v for t in w.tags}
        highway = tags.get("highway")
        if highway in HIGHWAYS:
            refs = [n.ref for n in w.nodes]
            self.ways.append((highway, tags, refs))
            self.needed.update(refs)


class NodeCollector(osmium.SimpleHandler):
    def __init__(self, needed):
        super().__init__()
        self.needed = needed
        self.coords = {}

    def node(self, n):
        if n.id in self.needed:
            self.coords[n.id] = (n.location.lat, n.location.lon)


def main(path, out):
    ways = WayCollector()
    ways.apply_file(path, locations=False)
    print("highway ways", len(ways.ways), "needed nodes", len(ways.needed), flush=True)
    nodes = NodeCollector(ways.needed)
    nodes.apply_file(path, locations=False)
    coords = nodes.coords
    print("coordinates", len(coords), flush=True)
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
    print("raw nodes", len(coords), "raw edges", sum(len(t) for t in directed.values()), flush=True)
    directed = contract(coords, directed)
    payload = serialise(coords, directed)
    with open(out, "w") as handle:
        json.dump(payload, handle, separators=(",", ":"))
    print("kept nodes", len(payload["nodes"]), "edges", len(payload["edges"]), flush=True)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
