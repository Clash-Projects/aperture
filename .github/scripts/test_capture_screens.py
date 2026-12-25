import unittest

from capture_screens import find_center

DUMP = """<?xml version='1.0'?><hierarchy>
<node text="Search anime" content-desc="" bounds="[0,0][100,50]"/>
<node text="" content-desc="Search" bounds="[100,200][300,400]"/>
<node text="Hidden" content-desc="" bounds="[5,5][5,5]"/>
</hierarchy>"""


class FindCenterTest(unittest.TestCase):
    def test_exact_match_beats_partial(self):
        self.assertEqual(find_center(DUMP, "search"), (200, 300))

    def test_partial_match(self):
        self.assertEqual(find_center(DUMP, "anime"), (50, 25))

    def test_zero_size_and_missing(self):
        self.assertIsNone(find_center(DUMP, "Hidden"))
        self.assertIsNone(find_center(DUMP, "Library"))


if __name__ == "__main__":
    unittest.main()
