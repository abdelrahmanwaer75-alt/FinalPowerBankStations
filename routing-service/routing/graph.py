"""Street graph loading and snapping, using only the standard library.

The file shape is the one the site ships:
    {"nodes": [[lat, lon], ...], "edges": [[from, to, metres, flags], ...]}
flags bit 0: walking allowed, bit 1: driving allowed, bits 2-4: road speed class.
"""
import json
import math
from array import array

# Metres per second for each road class; index = the class in the edge flags.
SPEEDS = (1.4, 0.7, 8.3, 11.1, 13.9, 16.7, 22.2, 27.8)
WALK_CLASS = 0
STEP_CLASS = 1


def haversine(lat1, lon1, lat2, lon2):
    radius = 6371000.0
    p = math.pi / 180
    d_lat = (lat2 - lat1) * p
    d_lon = (lon2 - lon1) * p
    h = math.sin(d_lat / 2) ** 2 + math.cos(lat1 * p) * math.cos(lat2 * p) * math.sin(d_lon / 2) ** 2
    return 2 * radius * math.asin(math.sqrt(h))


class Graph:
    """One area's streets, in flat arrays so a phone-sized city fits in memory."""

    def __init__(self, name, payload):
        self.name = name
        nodes = payload["nodes"]
        edges = payload["edges"]
        self.size = len(nodes)
        self.lat = array("d", (n[0] for n in nodes))
        self.lon = array("d", (n[1] for n in nodes))

        counts = array("i", bytes(4 * self.size))
        for edge in edges:
            counts[edge[0]] += 1
        offsets = array("i", bytes(4 * (self.size + 1)))
        running = 0
        for index in range(self.size):
            running += counts[index]
            offsets[index + 1] = running
        cursor = array("i", offsets[: self.size])
        total = len(edges)
        self.target = array("i", bytes(4 * total))
        self.metres = array("f", bytes(4 * total))
        self.walk_cost = array("f", bytes(4 * total))
        self.drive_cost = array("f", bytes(4 * total))
        for u, v, metres, flags in edges:
            slot = cursor[u]
            cursor[u] += 1
            self.target[slot] = v
            self.metres[slot] = metres
            speed_class = flags >> 2
            self.walk_cost[slot] = metres / SPEEDS[STEP_CLASS if speed_class == STEP_CLASS else WALK_CLASS] if flags & 1 else 0.0
            self.drive_cost[slot] = metres / SPEEDS[speed_class] if flags & 2 else 0.0
        self.offsets = offsets

        self.min_lat = min(self.lat)
        self.max_lat = max(self.lat)
        self.min_lon = min(self.lon)
        self.max_lon = max(self.lon)

        self.cell = 0.005
        self.grid = {}
        for index in range(self.size):
            key = (int(self.lat[index] // self.cell), int(self.lon[index] // self.cell))
            bucket = self.grid.get(key)
            if bucket is None:
                self.grid[key] = [index]
            else:
                bucket.append(index)

    def contains(self, lat, lon, margin_km=0.0):
        margin = margin_km / 111.0
        return (
            self.min_lat - margin <= lat <= self.max_lat + margin
            and self.min_lon - margin <= lon <= self.max_lon + margin
        )

    def nearest_node(self, lat, lon):
        row = int(lat // self.cell)
        col = int(lon // self.cell)
        best = None
        best_distance = float("inf")
        ring = 0
        while ring <= 4 and best_distance > 40:
            for r in range(row - ring, row + ring + 1):
                for c in range(col - ring, col + ring + 1):
                    if max(abs(r - row), abs(c - col)) != ring:
                        continue
                    bucket = self.grid.get((r, c))
                    if not bucket:
                        continue
                    for node in bucket:
                        distance = haversine(lat, lon, self.lat[node], self.lon[node])
                        if distance < best_distance:
                            best_distance = distance
                            best = node
            ring += 1
        if best is None:
            return None
        return best, best_distance

    def cost_array(self, mode):
        return self.drive_cost if mode == "DRIVING" else self.walk_cost


def load(path, name):
    with open(path, "r", encoding="utf-8") as handle:
        return Graph(name, json.load(handle))
