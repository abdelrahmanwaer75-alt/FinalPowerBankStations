"""Alternative street routes, the way a maps app offers them.

The best route comes from the same A* the page already uses. Alternatives are produced by
re-searching with the best route made expensive or impassable, which is cheap (one extra search
each) and produces genuinely different streets rather than the same line redrawn:

* penalty pass - every edge of the best route costs several times more, so the search prefers
  another street whenever one exists;
* corridor pass - the middle of the best route is blocked outright, forcing a detour around it.

An alternative is kept only when it shares less than `max_overlap` of its edges with the routes
already kept and costs no more than `max_factor` times the best route, so the page never shows
two identical lines or an absurd detour.
"""
import heapq

from .heuristic import heuristic


def _search(graph, start, goal, mode, banned_nodes=frozenset(), penalised=frozenset(), penalty=1.0):
    """A* over the street graph, optionally avoiding nodes and making chosen edges costly."""
    cost = graph.cost_array(mode)
    best = {start: 0.0}
    parent = {}
    done = set()
    frontier = [(0.0, 0.0, start)]

    while frontier:
        _, current_cost, current = heapq.heappop(frontier)
        if current in done:
            continue
        done.add(current)
        if current == goal:
            path = [current]
            while path[-1] != start:
                path.append(parent[path[-1]])
            path.reverse()
            return path, current_cost
        for edge in range(graph.offsets[current], graph.offsets[current + 1]):
            edge_cost = cost[edge]
            if not edge_cost:
                continue
            neighbour = graph.target[edge]
            if neighbour in done or neighbour in banned_nodes:
                continue
            if (current, neighbour) in penalised:
                edge_cost *= penalty
            next_cost = current_cost + edge_cost
            if next_cost < best.get(neighbour, float("inf")):
                best[neighbour] = next_cost
                parent[neighbour] = current
                heapq.heappush(frontier, (next_cost + heuristic(graph, neighbour, goal, mode), next_cost, neighbour))
    return None, None


def _edges(path):
    return [(path[i], path[i + 1]) for i in range(len(path) - 1)]


def _overlap(a, b):
    """How much of the shorter route is shared, as a fraction of that route's edges."""
    edges_a, edges_b = set(_edges(a)), set(_edges(b))
    if not edges_a or not edges_b:
        return 1.0
    return len(edges_a & edges_b) / min(len(edges_a), len(edges_b))


def _true_cost(graph, path, mode):
    cost = graph.cost_array(mode)
    total = 0.0
    for index in range(len(path) - 1):
        for edge in range(graph.offsets[path[index]], graph.offsets[path[index] + 1]):
            if graph.target[edge] == path[index + 1]:
                total += cost[edge]
                break
        else:
            return None
    return total


def _distance(graph, path):
    total = 0.0
    for index in range(len(path) - 1):
        for edge in range(graph.offsets[path[index]], graph.offsets[path[index] + 1]):
            if graph.target[edge] == path[index + 1]:
                total += graph.metres[edge]
                break
    return total


def alternatives(graph, start, goal, mode, want=2, max_factor=2.5, max_overlap=0.72):
    """The best route plus up to `want` different ones, best first."""
    first, first_cost = _search(graph, start, goal, mode)
    if first is None:
        return []
    kept = [{"path": first, "cost": first_cost, "distanceMeters": _distance(graph, first)}]
    primary_edges = frozenset(_edges(first))
    middle = first[len(first) // 4: max(len(first) // 4 + 1, len(first) * 3 // 4)]

    attempts = [
        {"penalised": primary_edges, "penalty": 6.0},
        {"banned_nodes": frozenset(middle)},
        {"penalised": primary_edges, "penalty": 2.5},
        {"banned_nodes": frozenset(first[len(first) // 3: len(first) * 2 // 3])},
    ]

    for attempt in attempts:
        if len(kept) > want:
            break
        path, _ = _search(graph, start, goal, mode, **attempt)
        if not path:
            continue
        cost = _true_cost(graph, path, mode)
        if cost is None or cost > kept[0]["cost"] * max_factor:
            continue
        if any(_overlap(path, other["path"]) > max_overlap for other in kept):
            continue
        kept.append({"path": path, "cost": cost, "distanceMeters": _distance(graph, path)})

    # The primary stays first; the alternatives are ordered by travel time so the list reads
    # fastest-first, whatever order the attempts happened to succeed in.
    rest = sorted(kept[1:], key=lambda item: item["cost"])
    return kept[:1] + rest[:want]
