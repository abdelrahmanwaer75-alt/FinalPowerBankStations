"""Route search service for the PowerBank site.

Runs the course project's own Uniform Cost Search and A* over the street graphs
the site ships, and answers one question: from this point, which station is
cheapest and along which streets. Standard library only, no dependencies.

    GET  /health   -> which graphs are loaded and how big they are
    POST /route    -> {"mode","algorithm","origin","stations"} -> best route

The site calls this instead of searching in the browser when the routing
service URL is configured; the browser copy stays as the fallback.
"""
import json
import os
import sys
import threading
import time
from collections import defaultdict, deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from routing.alternatives import alternatives as alternative_routes
from routing.astar import a_star_search
from routing.graph import Graph, load
from routing.ucs import uniform_cost_search

GRAPH_DIR = os.environ.get("GRAPH_DIR", os.path.join(os.path.dirname(os.path.abspath(__file__)), "graphs"))
AREAS = ("alexandria", "cairo", "alamein")
MAX_STATIONS = 20
RATE_LIMIT = 120          # requests per minute per address
RATE_WINDOW = 60.0

graphs = {}
_loading = threading.Lock()
_rate = defaultdict(deque)
_rate_lock = threading.Lock()


def load_graphs():
    with _loading:
        if graphs:
            return graphs
        for name in AREAS:
            path = os.path.join(GRAPH_DIR, name + ".json")
            if not os.path.exists(path):
                print("missing graph: %s" % path, flush=True)
                continue
            started = time.time()
            graphs[name] = load(path, name)
            print(
                "loaded %s: %d nodes, %d edges in %.1fs"
                % (name, graphs[name].size, len(graphs[name].target), time.time() - started),
                flush=True,
            )
    return graphs


def pick_area(lat, lon):
    """The graph whose streets cover this point, else the nearest one."""
    best = None
    best_gap = None
    for name, graph in graphs.items():
        if graph.contains(lat, lon, margin_km=5):
            centre_lat = (graph.min_lat + graph.max_lat) / 2
            centre_lon = (graph.min_lon + graph.max_lon) / 2
            gap = abs(lat - centre_lat) + abs(lon - centre_lon)
            if best is None or gap < best_gap:
                best = graph
                best_gap = gap
    return best


def plan(payload):
    mode = str(payload.get("mode", "WALKING")).upper()
    if mode not in ("WALKING", "DRIVING"):
        raise ValueError("mode must be WALKING or DRIVING")
    algorithm = str(payload.get("algorithm", "A_STAR")).upper()
    if algorithm not in ("A_STAR", "UCS"):
        raise ValueError("algorithm must be A_STAR or UCS")
    origin = payload.get("origin") or {}
    stations = payload.get("stations") or []
    if not isinstance(stations, list) or not stations:
        raise ValueError("stations is required")
    if len(stations) > MAX_STATIONS:
        raise ValueError("at most %d stations" % MAX_STATIONS)
    lat = float(origin.get("lat"))
    lon = float(origin.get("lng", origin.get("lon")))

    graph = pick_area(lat, lon)
    if graph is None:
        return {"status": "OUTSIDE_AREA", "area": None}

    snapped = graph.nearest_node(lat, lon)
    if snapped is None or snapped[1] > 5000:
        return {"status": "OUTSIDE_AREA", "area": graph.name}
    start, snap_metres = snapped

    search = a_star_search if algorithm == "A_STAR" else uniform_cost_search
    runs = []
    for station in stations:
        target = graph.nearest_node(float(station["lat"]), float(station["lng"]))
        if target is None:
            continue
        result = search(graph, start, target[0], mode)
        runs.append({"station": station, "result": result, "snapMetres": round(target[1], 1)})

    finished = [run for run in runs if run["result"]["cost"] is not None]
    if not finished:
        return {"status": "NO_ROUTE", "area": graph.name}
    finished.sort(key=lambda run: run["result"]["cost"])
    best = finished[0]
    comparison = uniform_cost_search(graph, start, best["result"]["route"][-1], mode) if algorithm == "A_STAR" else None

    # The chosen route plus up to two different ones, for the map to draw as options.
    routes = []
    try:
        for index, option in enumerate(
                alternative_routes(graph, start, best["result"]["route"][-1], mode, want=2)):
            routes.append({
                "kind": "primary" if index == 0 else "alternative",
                "durationSeconds": round(option["cost"], 1),
                "distanceMeters": round(option["distanceMeters"], 1),
                "path": [[round(graph.lat[node], 6), round(graph.lon[node], 6)] for node in option["path"]],
            })
    except Exception as error:  # noqa: BLE001 - a route is still useful without alternatives
        print("alternatives failed: %r" % (error,), flush=True)
        routes = []

    return {
        "status": "OK",
        "area": graph.name,
        "mode": mode,
        "algorithm": algorithm,
        "origin": {"snapMetres": round(snap_metres, 1)},
        "best": {
            "stationId": best["station"].get("id"),
            "durationSeconds": round(best["result"]["cost"], 1),
            "distanceMeters": best["result"]["distanceMeters"],
            "expanded": best["result"]["expanded"],
            "generated": best["result"]["generated"],
            "elapsedMs": best["result"]["elapsedMs"],
            "heuristicScale": best["result"]["heuristicScale"],
        },
        "comparison": {
            "ucsExpanded": comparison["expanded"] if comparison else None,
            "sameCost": bool(comparison and abs((comparison["cost"] or 0) - best["result"]["cost"]) < 0.5),
        },
        "path": [[round(graph.lat[node], 6), round(graph.lon[node], 6)] for node in best["result"]["route"]],
        "routes": routes,
        "runs": [
            {
                "stationId": run["station"].get("id"),
                "durationSeconds": None if run["result"]["cost"] is None else round(run["result"]["cost"], 1),
                "expanded": run["result"]["expanded"],
                "status": run["result"]["status"],
            }
            for run in runs
        ],
    }


def rate_ok(address):
    now = time.time()
    with _rate_lock:
        hits = _rate[address]
        while hits and now - hits[0] > RATE_WINDOW:
            hits.popleft()
        if len(hits) >= RATE_LIMIT:
            return False
        hits.append(now)
        return True


class Handler(BaseHTTPRequestHandler):
    server_version = "powerpanks-routing/1.0"

    def log_message(self, fmt, *args):
        print("%s - %s" % (self.address_string(), fmt % args), flush=True)

    def _cors(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Content-Type")
        self.send_header("Access-Control-Max-Age", "86400")

    def _send(self, status, payload):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self._cors()
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self.send_response(204)
        self._cors()
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self):
        if self.path.split("?")[0] in ("/health", "/"):
            self._send(200, {
                "status": "ok",
                "areas": {
                    name: {"nodes": graph.size, "edges": len(graph.target)}
                    for name, graph in graphs.items()
                },
            })
            return
        self._send(404, {"error": "not found"})

    def do_POST(self):
        if self.path.split("?")[0] != "/route":
            self._send(404, {"error": "not found"})
            return
        if not rate_ok(self.client_address[0]):
            self._send(429, {"error": "too many requests"})
            return
        try:
            length = int(self.headers.get("Content-Length") or 0)
            if length <= 0 or length > 100000:
                raise ValueError("body is required")
            payload = json.loads(self.rfile.read(length).decode("utf-8"))
            self._send(200, plan(payload))
        except ValueError as error:
            self._send(400, {"error": str(error)})
        except Exception as error:  # noqa: BLE001 - never leak a stack trace to the site
            print("route failed: %r" % (error,), flush=True)
            self._send(500, {"error": "route failed"})


def main():
    load_graphs()
    port = int(os.environ.get("PORT", "8080"))
    server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
    print("routing service listening on %d" % port, flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
