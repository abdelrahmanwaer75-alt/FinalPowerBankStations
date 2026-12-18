"""Uniform Cost Search, written the way the course project writes it."""
import heapq
import time

from .graph import haversine


def uniform_cost_search(graph, start, goal, mode):
    started = time.perf_counter()
    cost = graph.cost_array(mode)
    best = {start: 0.0}
    parent = {}
    expanded_set = set()
    frontier = [(0.0, start)]
    expanded = 0
    generated = 1

    while frontier:
        current_cost, current = heapq.heappop(frontier)
        if current in expanded_set:
            continue
        expanded_set.add(current)
        expanded += 1
        if current == goal:
            route = _rebuild(parent, start, goal)
            return _result(graph, route, best[goal], expanded, generated, started, "Success", mode)
        for edge in range(graph.offsets[current], graph.offsets[current + 1]):
            edge_cost = cost[edge]
            if not edge_cost:
                continue
            neighbour = graph.target[edge]
            if neighbour in expanded_set:
                continue
            next_cost = best[current] + edge_cost
            if next_cost < best.get(neighbour, float("inf")):
                best[neighbour] = next_cost
                parent[neighbour] = current
                generated += 1
                heapq.heappush(frontier, (next_cost, neighbour))
    return _result(graph, [], None, expanded, generated, started, "No route", mode)


def _rebuild(parent, start, goal):
    route = [goal]
    node = goal
    while node != start and node in parent:
        node = parent[node]
        route.append(node)
    route.reverse()
    return route


def _result(graph, route, cost, expanded, generated, started, status, mode):
    metres = 0.0
    for a, b in zip(route, route[1:]):
        metres += haversine(graph.lat[a], graph.lon[a], graph.lat[b], graph.lon[b])
    return {
        "route": route,
        "cost": cost,
        "distanceMeters": round(metres, 1),
        "expanded": expanded,
        "generated": generated,
        "elapsedMs": round((time.perf_counter() - started) * 1000, 2),
        "status": status,
        "heuristicScale": None,
    }
