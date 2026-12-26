import unittest

from capture_screens import expand_steps, find_center, find_focused_node, format_focus_line

DUMP = """<?xml version='1.0'?><hierarchy>
<node text="Search anime" content-desc="" bounds="[0,0][100,50]"/>
<node text="" content-desc="Search" bounds="[100,200][300,400]"/>
<node text="Hidden" content-desc="" bounds="[5,5][5,5]"/>
</hierarchy>"""

FOCUSED_DUMP = """<?xml version='1.0'?><hierarchy>
<node text="Home" class="android.view.View" focused="false" clickable="true" bounds="[0,0][100,100]"/>
<node text="Open Catalog Loader" content-desc="" class="android.widget.Button" focused="true" clickable="true" bounds="[500,600][900,680]"/>
</hierarchy>"""


class FindCenterTest(unittest.TestCase):
    def test_exact_match_beats_partial(self):
        self.assertEqual(find_center(DUMP, "search"), (200, 300))

    def test_partial_match(self):
        self.assertEqual(find_center(DUMP, "anime"), (50, 25))

    def test_zero_size_and_missing(self):
        self.assertIsNone(find_center(DUMP, "Hidden"))
        self.assertIsNone(find_center(DUMP, "Library"))


class FocusAndStepTest(unittest.TestCase):
    def test_find_focused_node(self):
        focused = find_focused_node(FOCUSED_DUMP)
        self.assertIsNotNone(focused)
        self.assertEqual(focused["text"], "Open Catalog Loader")
        self.assertEqual(focused["cls"], "Button")
        self.assertIn("Open Catalog Loader", format_focus_line("home", focused))

    def test_find_focused_node_none(self):
        self.assertIsNone(find_focused_node(DUMP))
        self.assertEqual(format_focus_line("home", None), "[home] NO_FOCUS")

    def test_expand_steps_with_repeat(self):
        self.assertEqual(
            expand_steps("wait:5|repeat:3:dpad:down|shot:after"),
            ["wait:5", "dpad:down", "dpad:down", "dpad:down", "shot:after"],
        )


if __name__ == "__main__":
    unittest.main()
