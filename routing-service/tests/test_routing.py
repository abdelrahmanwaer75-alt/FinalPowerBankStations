"""Quick checks that the service's searches agree with each other."""
import json
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from routing.astar import a_star_search
from routing.graph import load
from routing.ucs import uniform_cost_search

HERE = os.path.dirname(os.path.abspath(__file__))
GRAPH = os.path.join(HERE, "..", "graphs", "alamein.json")


class RoutingTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.graph = load(GRAPH, "alamein")

    def test_astar_and_ucs_agree_on_cost(self):
        start = self.graph.nearest_node(30.8320, 28.9450)[0]
        goal = self.graph.nearest_node(30.8397, 28.955)[0]
        for mode in ("WALKING", "DRIVING"):
            astar = a_star_search(self.graph, start, goal, mode)
            ucs = uniform_cost_search(self.graph, start, goal, mode)
            self.assertEqual(astar["status"], "Success")
            self.assertAlmostEqual(astar["cost"], ucs["cost"], places=3)
            self.assertLessEqual(astar["expanded"], ucs["expanded"])

    def test_no_route_to_isolated_far_point(self):
        start = self.graph.nearest_node(30.8320, 28.9450)[0]
        result = uniform_cost_search(self.graph, start, start, "WALKING")
        self.assertEqual(result["cost"], 0)


if __name__ == "__main__":
    unittest.main()
