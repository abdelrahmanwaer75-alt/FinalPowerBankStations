"""A* with the scaled straight-line estimate, in the course project's shape."""
import heapq
import time

from .graph import haversine
from .heuristic import heuristic, heuristic_scale
from .ucs import _rebuild, _result


def a_star_search(graph, start, goal, mode):
    started = time.perf_counter()
    scale = heuristic_scale(mode)
    cost = graph.cost_array(mode)
    best = {start: 0.0}
    parent = {}
    expanded_best = {}
    frontier = [(heuristic(graph, start, goal, mode), 0.0, start)]
    expanded = 0
    generated = 1

    while frontier:
        _, current_cost, current = heapq.heappop(frontier)
        if current in expanded_best:
            continue
        expanded_best[current] = current_cost
        expanded += 1
        if current == goal:
            route = _rebuild(parent, start, goal)
            result = _result(graph, route, current_cost, expanded, generated, started, "Success", mode)
            result["heuristicScale"] = scale
            return result
        for edge in range(graph.offsets[current], graph.offsets[current + 1]):
            edge_cost = cost[edge]
            if not edge_cost:
                continue
            neighbour = graph.target[edge]
            if neighbour in expanded_best:
                continue
            next_cost = current_cost + edge_cost
            if next_cost < best.get(neighbour, float("inf")):
                best[neighbour] = next_cost
                parent[neighbour] = current
                generated += 1
                heapq.heappush(
                    frontier,
                    (next_cost + heuristic(graph, neighbour, goal, mode), next_cost, neighbour),
                )
    result = _result(graph, [], None, expanded, generated, started, "No route", mode)
    result["heuristicScale"] = scale
    return result
