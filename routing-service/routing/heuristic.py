"""The straight-line estimate, scaled so it can never overestimate.

A route's cost is travel time in seconds. The fastest anything can move on a
street of this graph is SPEEDS[-1] metres per second, so the straight-line
distance divided by that speed is always a lower bound on the remaining time.
The scale is exactly 1 / max speed, which keeps the estimate admissible and
therefore keeps A* optimal, the same idea as the course project's scaled
Euclidean heuristic.
"""
from .graph import SPEEDS, WALK_CLASS, haversine


def heuristic(graph, node, goal, mode):
    max_speed = SPEEDS[-1] if mode == "DRIVING" else SPEEDS[WALK_CLASS]
    return haversine(graph.lat[node], graph.lon[node], graph.lat[goal], graph.lon[goal]) / max_speed


def heuristic_scale(mode):
    return 1.0 / (SPEEDS[-1] if mode == "DRIVING" else SPEEDS[WALK_CLASS])
