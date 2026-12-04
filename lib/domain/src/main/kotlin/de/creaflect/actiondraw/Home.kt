package de.creaflect.actiondraw

import java.io.File

/**
 * The folders the person's own things live in (F12.3): one home each for the boards, the concepts,
 * the sketches and the collages — together, where the person keeps them together, the library.
 * [label] is what a home is called, and what its folder is called in a library made for it.
 */
enum class Home(val label: String) {
    BOARDS("Boards"),
    CONCEPTS("Concepts"),
    SKETCHES("Sketches"),
    COLLAGES("Collages"),
}

/**
 * Points [home] at [dir], and lets what is remembered follow (F12.3). Where [dir] is the old
 * folder found again — moved, or on a drive with a new letter — what was kept inside the part that
 * moved ([movedRoot]) and is gone from there is kept where it is found now: the boards and the
 * concepts recorded, the recent ones, the folder Practice draws from. Every other home chosen and
 * gone that is found there is pointed there too: one found, all found. Nothing that is still where
 * it was is touched. The homes that changed, [home] first.
 */
fun Lib.moveHome(home: Home, dir: File): List<Home> {
    val old = preferences.home(home)
    preferences.setHome(home, dir.absoluteFile)
    val (from, to) = movedRoot(old, dir)
    boards.followHome(from, to)
    concepts.followHome(from, to)
    preferences.followHome(from, to)
    val alsoFound = Home.entries
        .filter { it != home && preferences.homeChosen(it) }
        .mapNotNull { other -> followed(preferences.home(other), from, to)?.takeIf { it.isDirectory }?.let { other to it } }
    alsoFound.forEach { (other, there) -> preferences.setHome(other, there) }
    return listOf(home) + alsoFound.map { it.first }
}
