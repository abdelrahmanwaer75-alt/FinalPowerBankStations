# Routing service

The course project's own Uniform Cost Search and A*, running over the street
graphs the site ships, so the search the site uses is Python.

    GET  /health   which graphs are loaded and how big they are
    POST /route    {"mode":"WALKING","algorithm":"A_STAR",
                    "origin":{"lat":31.2,"lng":29.92},
                    "stations":[{"id":53,"lat":31.238,"lng":30.0648}]}

Standard library only. No dependencies, nothing to install. The graphs are
read once at start-up and held in flat arrays (about 200 MB for all three
areas); every request is a plain search, roughly 0.1 to 0.7 CPU-seconds.

Environment: `PORT` (default 8080), `GRAPH_DIR` (default `./graphs`).

    docker build -t routing-service .
    docker run -p 8080:8080 routing-service
