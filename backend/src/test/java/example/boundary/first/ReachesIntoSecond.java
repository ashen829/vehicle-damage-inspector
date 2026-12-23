package example.boundary.first;

import example.boundary.second.internal.Hidden;

/** Breaks the module rule on purpose, so that a test can prove the check notices. */
public class ReachesIntoSecond {

    Hidden hidden = new Hidden();
}
