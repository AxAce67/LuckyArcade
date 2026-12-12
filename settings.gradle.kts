rootProject.name = "LuckyArcade"

// core: the rules (tickets for a score, the crane's grip, rankings) with no server API, so they can be tested on their own.
// paper: the plugin, with the machines in the world, the prize counter and the menus.
include(":core", ":paper")
