/**
 * The site's own copy of the course project's route search, running on a real
 * street graph loaded as a static file. Nothing is calculated on the server:
 * the graph is fetched when a page needs it, and the search runs in the tab.
 *
 * Graph file shape: { nodes: [[lat, lon], ...], edges: [[from, to, metres, flags], ...] }
 * flags bit 0: walking allowed, bit 1: driving allowed, bits 2-4: road speed class.
 */

/** Metres per second for each road class, index = the class in the edge flags. */
export const SPEEDS = [1.4, 0.7, 8.3, 11.1, 13.9, 16.7, 22.2, 27.8];
const WALK_CLASS = 0;
const STEP_CLASS = 1;

/** The areas the site ships a street graph for. */
export const AREAS = [
  {
    key: "alexandria",
    label: "Alexandria",
    file: "/graphs/alexandria.json",
    centre: [31.19, 29.98],
    radiusKm: 30,
  },
  {
    key: "cairo",
    label: "Cairo and Giza",
    file: "/graphs/cairo.json",
    centre: [30.03, 31.22],
    radiusKm: 25,
  },
  {
    key: "alamein",
    label: "Alamein",
    file: "/graphs/alamein.json",
    centre: [30.835, 28.945],
    radiusKm: 15,
  },
];

const areaCache = new Map();

function haversine(lat1, lon1, lat2, lon2) {
  const p = Math.PI / 180;
  const dLat = (lat2 - lat1) * p;
  const dLon = (lon2 - lon1) * p;
  const h =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1 * p) * Math.cos(lat2 * p) * Math.sin(dLon / 2) ** 2;
  return 2 * 6371000 * Math.asin(Math.sqrt(h));
}

function buildGraph(raw, area) {
  const size = raw.nodes.length;
  const lat = new Float64Array(size);
  const lon = new Float64Array(size);
  let minLat = 90;
  let maxLat = -90;
  let minLon = 180;
  let maxLon = -180;
  raw.nodes.forEach(([a, b], index) => {
    lat[index] = a;
    lon[index] = b;
    if (a < minLat) minLat = a;
    if (a > maxLat) maxLat = a;
    if (b < minLon) minLon = b;
    if (b > maxLon) maxLon = b;
  });

  const edges = raw.edges;
  const counts = new Uint32Array(size);
  for (const [u] of edges) counts[u] += 1;
  const offsets = new Uint32Array(size + 1);
  for (let i = 0; i < size; i += 1) offsets[i + 1] = offsets[i] + counts[i];
  const cursor = offsets.slice(0, size);
  const target = new Int32Array(edges.length);
  const walkCost = new Float32Array(edges.length);
  const driveCost = new Float32Array(edges.length);
  for (const [u, v, metres, flags] of edges) {
    const slot = cursor[u];
    cursor[u] += 1;
    target[slot] = v;
    const cls = flags >> 2;
    walkCost[slot] = flags & 1 ? metres / SPEEDS[cls === STEP_CLASS ? STEP_CLASS : WALK_CLASS] : 0;
    driveCost[slot] = flags & 2 ? metres / SPEEDS[cls] : 0;
  }

  // A coarse grid keeps "which node is the customer standing on" cheap.
  const cell = 0.005;
  const grid = new Map();
  for (let i = 0; i < size; i += 1) {
    const key = `${Math.floor(lat[i] / cell)}:${Math.floor(lon[i] / cell)}`;
    const bucket = grid.get(key);
    if (bucket) bucket.push(i);
    else grid.set(key, [i]);
  }

  return {
    area,
    size,
    lat,
    lon,
    offsets,
    target,
    walkCost,
    driveCost,
    grid,
    cell,
    bounds: { minLat, maxLat, minLon, maxLon },
  };
}

/** Load and index one area's graph. Repeat calls reuse the same promise. */
export function loadArea(area) {
  if (areaCache.has(area.key)) return areaCache.get(area.key);
  const promise = fetch(area.file)
    .then((response) => {
      if (!response.ok) throw new Error("graph-unavailable");
      return response.json();
    })
    .then((raw) => buildGraph(raw, area));
  areaCache.set(area.key, promise);
  return promise;
}

/** Nearest graph node to a coordinate, searching outwards ring by ring. */
export function nearestNode(graph, latitude, longitude) {
  const row = Math.floor(latitude / graph.cell);
  const col = Math.floor(longitude / graph.cell);
  let best = -1;
  let bestDistance = Infinity;
  for (let ring = 0; ring <= 4 && bestDistance > 40; ring += 1) {
    for (let r = row - ring; r <= row + ring; r += 1) {
      for (let c = col - ring; c <= col + ring; c += 1) {
        if (Math.max(Math.abs(r - row), Math.abs(c - col)) !== ring) continue;
        const bucket = graph.grid.get(`${r}:${c}`);
        if (!bucket) continue;
        for (const node of bucket) {
          const distance = haversine(latitude, longitude, graph.lat[node], graph.lon[node]);
          if (distance < bestDistance) {
            bestDistance = distance;
            best = node;
          }
        }
      }
    }
  }
  return best < 0 ? null : { node: best, distance: bestDistance };
}

class MinHeap {
  constructor() {
    this.f = [];
    this.n = [];
  }

  get size() {
    return this.f.length;
  }

  push(f, node) {
    const fList = this.f;
    const nList = this.n;
    let i = fList.length;
    fList.push(f);
    nList.push(node);
    while (i > 0) {
      const parent = (i - 1) >> 1;
      if (fList[parent] <= fList[i]) break;
      [fList[parent], fList[i]] = [fList[i], fList[parent]];
      [nList[parent], nList[i]] = [nList[i], nList[parent]];
      i = parent;
    }
  }

  pop() {
    const fList = this.f;
    const nList = this.n;
    const topF = fList[0];
    const topN = nList[0];
    const lastF = fList.pop();
    const lastN = nList.pop();
    if (fList.length) {
      fList[0] = lastF;
      nList[0] = lastN;
      let i = 0;
      for (;;) {
        const left = i * 2 + 1;
        const right = left + 1;
        let smallest = i;
        if (left < fList.length && fList[left] < fList[smallest]) smallest = left;
        if (right < fList.length && fList[right] < fList[smallest]) smallest = right;
        if (smallest === i) break;
        [fList[smallest], fList[i]] = [fList[i], fList[smallest]];
        [nList[smallest], nList[i]] = [nList[i], nList[smallest]];
        i = smallest;
      }
    }
    return { f: topF, node: topN };
  }
}

/**
 * Uniform Cost Search, written the way the course project writes it: a frontier
 * ordered by cost, a best-cost table, and a parent table used to rebuild the
 * route once the goal is expanded.
 */
export function uniformCostSearch(graph, start, goal, mode) {
  const started = performance.now();
  if (start == null || goal == null) {
    return { path: [], cost: null, expanded: 0, generated: 0, ms: 0, status: "Invalid station" };
  }
  const cost = mode === "DRIVING" ? graph.driveCost : graph.walkCost;
  const best = new Float64Array(graph.size).fill(Infinity);
  const parent = new Int32Array(graph.size).fill(-1);
  const expandedSet = new Uint8Array(graph.size);
  const heap = new MinHeap();
  best[start] = 0;
  heap.push(0, start);
  let expanded = 0;
  let generated = 1;

  while (heap.size) {
    const { node } = heap.pop();
    if (expandedSet[node]) continue;
    expandedSet[node] = 1;
    expanded += 1;
    if (node === goal) {
      return {
        path: rebuild(graph, parent, start, goal),
        cost: best[goal],
        expanded,
        generated,
        ms: performance.now() - started,
        status: "Success",
        heuristicScale: null,
      };
    }
    for (let edge = graph.offsets[node]; edge < graph.offsets[node + 1]; edge += 1) {
      const edgeCost = cost[edge];
      if (!edgeCost) continue;
      const next = graph.target[edge];
      if (expandedSet[next]) continue;
      const nextCost = best[node] + edgeCost;
      if (nextCost < best[next]) {
        best[next] = nextCost;
        parent[next] = node;
        generated += 1;
        heap.push(nextCost, next);
      }
    }
  }
  return { path: [], cost: null, expanded, generated, ms: performance.now() - started, status: "No route" };
}

/**
 * A* with the project's scaled straight-line estimate. The estimate is the
 * straight-line distance to the goal divided by the fastest speed the mode
 * allows, which can never be larger than the real remaining travel time, so
 * the route stays optimal and the estimate is always doing work.
 */
export function aStarSearch(graph, start, goal, mode) {
  const started = performance.now();
  if (start == null || goal == null) {
    return { path: [], cost: null, expanded: 0, generated: 0, ms: 0, status: "Invalid station", heuristicScale: null };
  }
  const maxSpeed = mode === "DRIVING" ? SPEEDS[SPEEDS.length - 1] : SPEEDS[WALK_CLASS];
  const scale = 1 / maxSpeed;
  const goalLat = graph.lat[goal];
  const goalLon = graph.lon[goal];
  const h = (node) => haversine(graph.lat[node], graph.lon[node], goalLat, goalLon) * scale;

  const cost = mode === "DRIVING" ? graph.driveCost : graph.walkCost;
  const best = new Float64Array(graph.size).fill(Infinity);
  const parent = new Int32Array(graph.size).fill(-1);
  const expandedSet = new Uint8Array(graph.size);
  const heap = new MinHeap();
  best[start] = 0;
  heap.push(h(start), start);
  let expanded = 0;
  let generated = 1;

  while (heap.size) {
    const { node } = heap.pop();
    if (expandedSet[node]) continue;
    expandedSet[node] = 1;
    expanded += 1;
    if (node === goal) {
      return {
        path: rebuild(graph, parent, start, goal),
        cost: best[goal],
        expanded,
        generated,
        ms: performance.now() - started,
        status: "Success",
        heuristicScale: scale,
      };
    }
    for (let edge = graph.offsets[node]; edge < graph.offsets[node + 1]; edge += 1) {
      const edgeCost = cost[edge];
      if (!edgeCost) continue;
      const next = graph.target[edge];
      if (expandedSet[next]) continue;
      const nextCost = best[node] + edgeCost;
      if (nextCost < best[next]) {
        best[next] = nextCost;
        parent[next] = node;
        generated += 1;
        heap.push(nextCost + h(next), next);
      }
    }
  }
  return { path: [], cost: null, expanded, generated, ms: performance.now() - started, status: "No route", heuristicScale: scale };
}

function rebuild(graph, parent, start, goal) {
  const path = [];
  let node = goal;
  let guard = 0;
  while (node !== -1 && guard < graph.size) {
    path.push(node);
    if (node === start) break;
    node = parent[node];
    guard += 1;
  }
  return path.reverse();
}

/**
 * The area to search for this point. The area is chosen from the small
 * centre/radius table first, so a visit downloads one graph, never both.
 */
export async function areaFor(latitude, longitude, maxKm = 5) {
  const ranked = AREAS.map((area) => ({
    area,
    distance:
      haversine(latitude, longitude, area.centre[0], area.centre[1]) - area.radiusKm * 1000,
  }))
    .filter((entry) => entry.distance <= maxKm * 1000)
    .sort((a, b) => a.distance - b.distance);
  for (const entry of ranked) {
    try {
      const graph = await loadArea(entry.area);
      const snapped = nearestNode(graph, latitude, longitude);
      if (snapped && snapped.distance <= maxKm * 1000) {
        return { graph, snapped };
      }
    } catch {
      /* try the next area */
    }
  }
  return null;
}

/**
 * Run the search from one point to every candidate station and return the
 * cheapest, with the numbers each algorithm needed.
 */
export function planToStations(graph, startLat, startLng, stations, mode, algorithm = "A_STAR") {
  const origin = nearestNode(graph, startLat, startLng);
  if (!origin) return null;
  const runs = [];
  for (const station of stations) {
    const target = nearestNode(graph, Number(station.latitude), Number(station.longitude));
    if (!target) continue;
    const search = algorithm === "UCS" ? uniformCostSearch : aStarSearch;
    const result = search(graph, origin.node, target.node, mode);
    runs.push({ station, snapped: target, result });
  }
  const finished = runs.filter((run) => run.result.cost != null);
  if (!finished.length) return null;
  finished.sort((a, b) => a.result.cost - b.result.cost);
  return {
    origin: { lat: startLat, lng: startLng, node: origin.node, distance: origin.distance },
    best: finished[0],
    runs: finished,
    algorithm,
  };
}

/** Route coordinates ready for a Leaflet polyline. */
export function pathLatLngs(graph, path) {
  return path.map((node) => [graph.lat[node], graph.lon[node]]);
}


/**
 * When a routing service is configured, the search runs there, in Python, with
 * the course project's own algorithms. The browser copy stays as the fallback
 * so the page still works if the service is down.
 */
const SERVICE_URL = String(import.meta.env.VITE_ROUTING_API_URL || "").replace(/\/$/, "");

export function routingServiceUrl() {
  return SERVICE_URL;
}

async function planWithService(origin, stations, mode, algorithm) {
  const response = await fetch(`${SERVICE_URL}/route`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      mode,
      algorithm,
      origin: { lat: origin.lat, lng: origin.lng },
      stations: stations.map((station) => ({
        id: station.id,
        lat: Number(station.latitude),
        lng: Number(station.longitude),
      })),
    }),
  });
  if (!response.ok) throw new Error(`routing service ${response.status}`);
  return response.json();
}

/**
 * One entry point for both pages: the Python service when it is configured and
 * reachable, otherwise the same search in this tab.
 */
/** Straight-line metres, used to keep the search to the nearest stations only. */
function straightLine(origin, station) {
  return haversine(origin.lat, origin.lng, Number(station.latitude), Number(station.longitude));
}

/**
 * A station is worth routing to only when it is open and actually holds a unit.
 * "Old Station Closed" is still ACTIVE in the catalogue with 0 units, so the count
 * is what decides, not the status alone.
 */
export function stationHasUnits(station) {
  const status = String(station?.status || "").toUpperCase();
  return status === "ACTIVE" && Number(station?.availableCount || 0) > 0;
}

export async function planRoute({ origin, stations, mode, algorithm = "A_STAR", requireAvailable = true }) {
  // Only stations that can serve the customer; when none can, the nearest station is
  // still the honest answer, so the page can say so instead of failing.
  const usable = requireAvailable ? stations.filter(stationHasUnits) : stations;
  const noUnitsNearby = requireAvailable && usable.length === 0;
  const pool = usable.length ? usable : stations;

  // Searching every station is wasted work when a station 30 km away can never
  // win; six nearest is far more than a customer would ever walk or drive.
  const nearest = [...pool]
    .sort((a, b) => straightLine(origin, a) - straightLine(origin, b))
    .slice(0, 6);
  stations = nearest;
  if (SERVICE_URL) {
    try {
      const data = await planWithService(origin, stations, mode, algorithm);
      if (data.status === "OUTSIDE_AREA") return { status: "OUTSIDE_AREA" };
      if (data.status === "NO_ROUTE") return { status: "NO_ROUTE" };
      const station =
        stations.find((row) => Number(row.id) === Number(data.best.stationId)) || null;
      // The service returns the chosen route first, then up to two different ones.
      const options = Array.isArray(data.routes) && data.routes.length
        ? data.routes
        : [{ kind: "primary", durationSeconds: data.best.durationSeconds, distanceMeters: data.best.distanceMeters, path: data.path }];
      return {
        status: "OK",
        source: "service",
        area: data.area,
        noUnitsNearby,
        station,
        durationSeconds: data.best.durationSeconds,
        distanceMeters: data.best.distanceMeters,
        expanded: data.best.expanded,
        ucsExpanded: data.comparison?.ucsExpanded ?? null,
        sameCost: data.comparison?.sameCost ?? null,
        candidates: data.runs.length,
        points: data.path,
        routes: options.map((option, index) => ({
          kind: option.kind || (index === 0 ? "primary" : "alternative"),
          durationSeconds: option.durationSeconds,
          distanceMeters: option.distanceMeters,
          points: option.path,
        })),
      };
    } catch {
      /* fall through to the browser copy */
    }
  }

  const area = await areaFor(origin.lat, origin.lng);
  if (!area) return { status: "OUTSIDE_AREA" };
  const graph = area.graph;
  const candidates = stations.filter((row) => {
    const lat = Number(row.latitude);
    const lng = Number(row.longitude);
    const { minLat, maxLat, minLon, maxLon } = graph.bounds;
    return lat >= minLat && lat <= maxLat && lng >= minLon && lng <= maxLon;
  });
  if (!candidates.length) return { status: "NO_ROUTE" };
  const plan = planToStations(graph, origin.lat, origin.lng, candidates, mode, algorithm);
  if (!plan) return { status: "NO_ROUTE" };
  const best = plan.best;
  const comparison = uniformCostSearch(graph, plan.origin.node, best.snapped.node, mode);
  return {
    status: "OK",
    source: "browser",
    area: graph.area.key,
    noUnitsNearby,
    station: best.station,
    durationSeconds: best.result.cost,
    distanceMeters: null,
    expanded: best.result.expanded,
    ucsExpanded: comparison.expanded,
    sameCost: Math.abs((comparison.cost ?? -1) - best.result.cost) < 0.5,
    candidates: plan.runs.length,
    points: pathLatLngs(graph, best.result.path),
  };
}
