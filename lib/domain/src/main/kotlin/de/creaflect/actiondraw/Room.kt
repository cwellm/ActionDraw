package de.creaflect.actiondraw

/**
 * The rooms of ActionDraw: the six of CONCEPT.md (*The six rooms*), one per stage of the way from an
 * idea to a finished piece, and the Colour room for choosing colours (ROADMAP M12) — what the
 * palette shows, where a hand-off leads, what the person was in last.
 * How a room looks — its pigment — is the design system's to say.
 */
enum class Room(val label: String) {
    PRACTICE("Practice"),
    LENS("Lens"),
    BOARDS("Boards"),
    CONCEPTS("Concepts"),
    SKETCH("Sketch"),
    COLLAGE("Collage"),
    COLOUR("Colour"),
}
