"""Build a small street graph for the PowerBank site from OpenStreetMap.

Reads highway ways for the given bounding boxes from Overpass, keeps walking and
driving access per direction, contracts chains of degree-2 nodes, and writes one
compact JSON file the browser can load on demand.
"""
import json, math, sys, urllib.parse, urllib.request
from collections import defaultdict, deque

OVERPASS = "https://overpass.kumi.systems/api/interpreter"
UA = "powerpanks-route-builder/1.0"

HIGHWAYS = {
    "motorway", "motorway_link", "trunk", "trunk_link", "primary", "primary_link",
    "secondary", "secondary_link", "tertiary", "tertiary_link", "unclassified",
    "residential", "living_street", "service", "road", "pedestrian", "footway",
    "path", "steps", "track", "cycleway",
}
# speed classes, metres per second
SPEEDS = [1.4, 0.7, 8.3, 11.1, 13.9, 16.7, 22.2, 27.8]
WALK_ONLY = {"footway", "path", "pedestrian", "steps", "cycleway"}
NO_WALK = {"motorway", "motorway_link"}


def fetch(bboxes):
    parts = "".join('way["highway"](%s);' % ",".join(str(v) for v in b) for b in bboxes)
    query = "[out:json][timeout:300];(" + parts + ");out body;>;out skel qt;"
    data = urllib.parse.urlencode({"data": query}).encode()
    req = urllib.request.Request(OVERPASS, data=data, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=600) as response:
        return json.load(response)


def haversine(a, b):
    lat1, lon1 = a
    lat2, lon2 = b
    p = math.pi / 180
    dlat = (lat2 - lat1) * p
    dlon = (lon2 - lon1) * p
    h = math.sin(dlat / 2) ** 2 + math.cos(lat1 * p) * math.cos(lat2 * p) * math.sin(dlon / 2) ** 2
    return 2 * 6371000 * math.asin(math.sqrt(h))


def access(tags, highway):
    if tags.get("access") in ("private", "no"):
        return False, False
    walk = highway not in NO_WALK
    drive = highway not in WALK_ONLY
    if tags.get("foot") == "no":
        walk = False
    if tags.get("foot") in ("yes", "designated") and highway in NO_WALK:
        walk = True
    if tags.get("motor_vehicle") == "no" or tags.get("vehicle") == "no":
        drive = False
    return walk, drive


def speed_class(highway):
    if highway == "steps":
        return 1
    if highway in ("motorway", "motorway_link"):
        return 7
    if highway in ("trunk", "trunk_link"):
        return 6
    if highway in ("primary", "primary_link"):
        return 5
    if highway in ("secondary", "secondary_link"):
        return 4
    if highway in ("tertiary", "tertiary_link"):
        return 3
    return 2


def build(data):
    coords = {}
    directed = defaultdict(dict)  # u -> v -> [dist, flags]
    for el in data["elements"]:
        if el["type"] == "node":
            coords[el["id"]] = (el["lat"], el["lon"])
    for el in data["elements"]:
        if el["type"] != "way":
            continue
        tags = el.get("tags") or {}
        highway = tags.get("highway")
        if highway not in HIGHWAYS:
            continue
        walk, drive = access(tags, highway)
        if not (walk or drive):
            continue
        cls = speed_class(highway)
        oneway = tags.get("oneway") in ("yes", "1", "true") or tags.get("junction") == "roundabout"
        reverse = tags.get("oneway") == "-1"
        seq = el["nodes"]
        for a, b in zip(seq, seq[1:]):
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
    return coords, directed


def add_edge(directed, u, v, dist, walk, drive, cls):
    flags = (1 if walk else 0) | (2 if drive else 0) | (cls << 2)
    current = directed[u].get(v)
    if current is None:
        directed[u][v] = [dist, flags]
    else:
        # keep the cheapest travel time and the widest access
        merged = current[1] | flags
        keep = current if current[0] / SPEEDS[current[1] >> 2] <= dist / SPEEDS[cls] else [dist, flags]
        directed[u][v] = [keep[0], merged & ~(0b111 << 2) | (keep[1] & (0b111 << 2))]


def contract(coords, directed):
    """Merge chains of degree-2 nodes so the shipped file stays small."""
    neighbours = defaultdict(set)
    for u, targets in directed.items():
        for v in targets:
            neighbours[u].add(v)
            neighbours[v].add(u)
    queue = deque(n for n, s in neighbours.items() if len(s) == 2)
    queued = set(queue)
    removed = set()
    while queue:
        node = queue.popleft()
        queued.discard(node)
        if node in removed or len(neighbours[node]) != 2 or node not in coords:
            continue
        a, b = tuple(neighbours[node])
        if a == b or a not in coords or b not in coords:
            continue
        out_edges = directed.get(node, {})
        if a not in out_edges or b not in out_edges:
            continue
        if node in directed.get(a, {}):
            first, second = directed[a][node], out_edges[b]
            if (first[1] >> 2) == (second[1] >> 2) and (first[1] & 3) and (second[1] & 3):
                add_edge(directed, a, b, first[0] + second[0],
                         bool(first[1] & 1), bool(first[1] & 2), first[1] >> 2)
        if node in directed.get(b, {}):
            first, second = directed[b][node], out_edges[a]
            if (first[1] >> 2) == (second[1] >> 2) and (first[1] & 3) and (second[1] & 3):
                add_edge(directed, b, a, first[0] + second[0],
                         bool(first[1] & 1), bool(first[1] & 2), first[1] >> 2)
        for other in (a, b):
            directed.get(other, {}).pop(node, None)
            neighbours[other].discard(node)
        directed.pop(node, None)
        neighbours.pop(node, None)
        coords.pop(node, None)
        removed.add(node)
        neighbours[a].add(b)
        neighbours[b].add(a)
        for other in (a, b):
            if len(neighbours[other]) == 2 and other not in queued and other not in removed:
                queue.append(other)
                queued.add(other)
    return directed


def serialise(coords, directed):
    index = {node: i for i, node in enumerate(coords)}
    nodes = [[round(lat, 5), round(lon, 5)] for node, (lat, lon) in
             ((n, coords[n]) for n in index)]
    edges = []
    for u, targets in directed.items():
        if u not in index:
            continue
        for v, (dist, flags) in targets.items():
            if v not in index:
                continue
            edges.append([index[u], index[v], int(round(dist)), flags])
    return {"nodes": nodes, "edges": edges}


def main():
    areas = {
        "alexandria": [(31.08, 29.80, 31.32, 30.10)],
        "alamein": [(30.72, 28.80, 31.05, 29.25)],
    }
    out = {}
    for name, bboxes in areas.items():
        print("fetching", name, flush=True)
        data = fetch(bboxes)
        print("  elements", len(data["elements"]), flush=True)
        coords, directed = build(data)
        print("  raw nodes", len(coords), "raw directed edges", sum(len(t) for t in directed.values()), flush=True)
        directed = contract(coords, directed)
        payload = serialise(coords, directed)
        path = "/tmp/graph/%s.json" % name
        with open(path, "w") as handle:
            json.dump(payload, handle, separators=(",", ":"))
        print("  kept nodes", len(payload["nodes"]), "edges", len(payload["edges"]), flush=True)
        out[name] = payload
    with open("/tmp/graph/coast.json", "w") as handle:
        json.dump({"areas": out}, handle, separators=(",", ":"))
    print("wrote coast.json")


if __name__ == "__main__":
    main()
