package app.rsmusa.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun icon(vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
    for (path in paths) builder.addPath(addPathNodes(path), PathFillType.EvenOdd, fill = SolidColor(Color.White))
    return builder.build()
}

/* Parts shared by the repeat icons. */
private const val ARROW = "M3,17.8h13v-3.3l5,4.5l-5,4.5v-3.3H3z"
private const val LOOP = "M7,7h10v3l4,-4l-4,-4v3H5v6h2zM17,17H7v-3l-4,4l4,4v-3h12v-6h-2z"
// Parts shared by the selection and shuffle icons.
private const val DASHED =
    "M3,3h2v2H3zM7,3h2v2H7zM11,3h2v2h-2zM15,3h2v2h-2zM19,3h2v2h-2zM19,7h2v2h-2zM19,11h2v2h-2zM19,15h2v2h-2zM19,19h2v2h-2zM15,19h2v2h-2zM11,19h2v2h-2zM7,19h2v2H7zM3,19h2v2H3zM3,15h2v2H3zM3,11h2v2H3zM3,7h2v2H3z"
private const val SMALL_ONE = "M11.2,2h2.6v11h-2.4v-8.4l-2.2,0.8v-2.2z"

/** The icons, drawn after the reference screenshots. */
object Icons {
    val Heart = icon("M16.5,3c-1.74,0 -3.41,0.81 -4.5,2.09C10.91,3.81 9.24,3 7.5,3C4.42,3 2,5.42 2,8.5c0,3.78 3.4,6.86 8.55,11.54L12,21.35l1.45,-1.32C18.6,15.36 22,12.28 22,8.5C22,5.42 19.58,3 16.5,3zM12.1,18.55l-0.1,0.1l-0.1,-0.1C7.14,14.24 4,11.39 4,8.5C4,6.5 5.5,5 7.5,5c1.54,0 3.04,0.99 3.57,2.36h1.87C13.46,5.99 14.96,5 16.5,5c2,0 3.5,1.5 3.5,3.5c0,2.89 -3.14,5.74 -7.9,10.05z")
    val Info = icon("M11,7h2v2h-2zM11,11h2v6h-2zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2zM12,20c-4.41,0 -8,-3.59 -8,-8s3.59,-8 8,-8s8,3.59 8,8S16.41,20 12,20z")
    val PlaylistAdd = icon("M14,10H3v2h11zM14,6H3v2h11zM18,14v-4h-2v4h-4v2h4v4h2v-4h4v-2zM3,16h7v-2H3z")
    val Sleep = icon("M12,4a9,9 0,1 0,0 18a9,9 0,0 0,0 -18zM12,20a7,7 0,1 1,0 -14a7,7 0,0 1,0 14zM9,9h6v1.8L11.5,15H15v2H9v-1.8L12.5,11H9zM7.9,3.4L6.6,1.9L2,5.7l1.3,1.5zM22,5.7l-4.6,-3.9l-1.3,1.5l4.6,3.9z")
    val MoreBox = icon("M6,3h12a3,3 0,0 1,3 3v12a3,3 0,0 1,-3 3H6a3,3 0,0 1,-3 -3V6a3,3 0,0 1,3 -3zM7,10.5a1.5,1.5 0,1 0,0 3a1.5,1.5 0,0 0,0 -3zM12,10.5a1.5,1.5 0,1 0,0 3a1.5,1.5 0,0 0,0 -3zM17,10.5a1.5,1.5 0,1 0,0 3a1.5,1.5 0,0 0,0 -3z")
    val StopAfterSong = icon("M11,4h3.4v16h-3v-12.6l-3.2,1.1v-2.8z")
    val PauseNext = icon("M7.2,2h2.6v11h-2.4v-8.4l-2.2,0.8v-2.2z", "M13,2h3v11h-3z", ARROW)
    val PlayNext = icon(SMALL_ONE, ARROW)
    val RepeatOne = icon(LOOP, "M13,15V9h-1l-2,1v1h1.5v4z")
    val StopAfterQueue = icon(
        "M12,4a6,7 0,1 1,0 14a6,7 0,1 1,0 -14zM12,6.8a3.2,4.2 0,1 0,0 8.4a3.2,4.2 0,1 0,0 -8.4z",
        "M12.4,15l1.9,-1.7l4.2,5.2l-1.9,1.6z",
    )
    val NextQueue = icon(
        "M11.5,1a5.5,6 0,1 1,0 12a5.5,6 0,1 1,0 -12zM11.5,3.4a3,3.6 0,1 0,0 7.2a3,3.6 0,1 0,0 -7.2z",
        "M12,10.2l1.7,-1.5l3.6,4.2l-1.7,1.5z",
        ARROW,
    )
    val RepeatQueue = icon(
        LOOP,
        "M12,8.2a3,3.6 0,1 1,0 7.2a3,3.6 0,1 1,0 -7.2zM12,9.8a1.4,2 0,1 0,0 4a1.4,2 0,1 0,0 -4z",
        "M12.2,13.8l1.1,-0.9l1.9,2.3l-1.1,0.9z",
    )
    val ShuffleOff = icon("M3,7h14V4l4,4l-4,4V9H3zM3,15h14v-3l4,4l-4,4v-3H3z")
    val Shuffle = icon("M10.59,9.17L5.41,4L4,5.41l5.17,5.17zM14.5,4l2.04,2.04L4,18.59L5.41,20L17.96,7.46L20,9.5V4zM14.83,13.41l-1.41,1.41l3.13,3.13L14.5,20H20v-5.5l-2.04,2.04z")
    val AdvancedShuffle = icon("M10.59,9.17L5.41,4L4,5.41l5.17,5.17zM14.5,4l2.04,2.04L4,18.59L5.41,20L17.96,7.46L20,9.5V4zM14.83,13.41l-1.41,1.41l3.13,3.13L14.5,20H20v-5.5l-2.04,2.04z", "M3,3l6,1.5l-4.5,4.5z")
    val Volume = icon("M3,9v6h4l5,5V4L7,9H3zM16.5,12c0,-1.77 -1.02,-3.29 -2.5,-4.03v8.05c1.48,-0.73 2.5,-2.25 2.5,-4.02z")
    val Previous = icon("M6,6h2v12H6zM9.5,12l8.5,6V6z")
    val Next = icon("M6,18l8.5,-6L6,6zM16,6v12h2V6z")
    val Play = icon("M8,5v14l11,-7z")
    val Pause = icon("M6,19h4V5H6zM14,5v14h4V5z")
    val Back = icon("M20,11H7.83l5.59,-5.59L12,4l-8,8l8,8l1.41,-1.41L7.83,13H20z")
    val OpenNew = icon("M19,19H5V5h7V3H5c-1.11,0 -2,0.9 -2,2v14c0,1.1 0.89,2 2,2h14c1.1,0 2,-0.9 2,-2v-7h-2zM14,3v2h3.59l-9.83,9.83l1.41,1.41L19,6.41V10h2V3z")
    val Gear = icon("M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6s-1.62,3.6 -3.6,3.6z")
    val Stopwatch = icon("M9,1h6v2H9zM12,4a9,9 0,1 0,0 18a9,9 0,0 0,0 -18zM12,20a7,7 0,1 1,0 -14a7,7 0,0 1,0 14zM11,8h2v6h-2z")
    val Sort = icon("M3,18h6v-2H3zM3,6v2h18V6zM3,13h12v-2H3z")
    val Search = icon("M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5C16,5.91 13.09,3 9.5,3S3,5.91 3,9.5S5.91,16 9.5,16c1.61,0 3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5S14,7.01 14,9.5S11.99,14 9.5,14z")
    val Queue = icon("M15,6H3v2h12zM15,10H3v2h12zM3,16h8v-2H3zM17,6v8.18C16.69,14.07 16.35,14 16,14c-1.66,0 -3,1.34 -3,3s1.34,3 3,3s3,-1.34 3,-3V8h3V6z")
    val Player = icon("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2zM10,16.5v-9l6,4.5z")
    val Folder = icon("M10,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8z")
    val FolderOutline = icon("M10,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8c0,-1.1 -0.9,-2 -2,-2h-8zM4,8h16v10H4z")
    val Album = icon("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2zM12,7.5a4.5,4.5 0,1 0,0 9a4.5,4.5 0,0 0,0 -9zM12,11a1,1 0,1 0,0 2a1,1 0,0 0,0 -2z")
    val Person = icon("M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4s-4,1.79 -4,4s1.79,4 4,4zM12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z")
    val Genre = icon("M21.41,11.58l-9,-9C12.05,2.22 11.55,2 11,2H4C2.9,2 2,2.9 2,4v7c0,0.55 0.22,1.05 0.59,1.42l9,9C11.95,21.78 12.45,22 13,22s1.05,-0.22 1.41,-0.59l7,-7C21.78,14.05 22,13.55 22,13s-0.23,-1.06 -0.59,-1.42zM5.5,4a1.5,1.5 0,1 0,0 3a1.5,1.5 0,0 0,0 -3z")
    val Playlists = icon("M4,6H2v14c0,1.1 0.9,2 2,2h14v-2H4zM20,2H8C6.9,2 6,2.9 6,4v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zM18,7h-3v5.5c0,1.38 -1.12,2.5 -2.5,2.5S10,13.88 10,12.5s1.12,-2.5 2.5,-2.5c0.57,0 1.08,0.19 1.5,0.51V5h4z")
    /** The note of [Playlists], shown where a song has no cover. */
    val Note = icon("M16,9h-3v5.5c0,1.38 -1.12,2.5 -2.5,2.5S8,15.88 8,14.5s1.12,-2.5 2.5,-2.5c0.57,0 1.08,0.19 1.5,0.51V7h4z")
    val MoreVert = icon("M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2s-2,0.9 -2,2s0.9,2 2,2zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2s-0.9,-2 -2,-2zM12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2s-0.9,-2 -2,-2z")
    val Check = icon("M9,16.17L4.83,12l-1.42,1.41L9,19L21,7l-1.41,-1.41z")
    val Cancel = icon("M12,2C6.47,2 2,6.47 2,12s4.47,10 10,10s10,-4.47 10,-10S17.53,2 12,2zM17,15.59L15.59,17L12,13.41L8.41,17L7,15.59L10.59,12L7,8.41L8.41,7L12,10.59L15.59,7L17,8.41L13.41,12z")
    val ExpandLess = icon("M12,8l-6,6l1.41,1.41L12,10.83l4.59,4.58L18,14z")
    val SelectAll = icon(DASHED, "M7,7h10v10H7zM9,9v6h6V9z")
    val Deselect = icon(DASHED, "M2,3.4L3.4,2L22,20.6L20.6,22z")
    val SelectBetween = icon("M3,3h18v18H3zM5,5v14h14V5z", "M8,8h8v8H8zM10,10v4h4v-4z")
    val SelectInvert = icon(DASHED, "M7,7h10v10H7zM8,8v8h8z")
    val QueuePlay = icon("M3,10h11v2H3zM3,6h11v2H3zM3,14h7v2H3zM16,13v8l6,-4z")
    val HeartFull = icon("M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5C2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3C19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54z")
    val Edit = icon("M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83l3.75,3.75z")
    val FolderMove = icon("M20,6h-8l-2,-2H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8C22,6.9 21.1,6 20,6zM12,17v-3H8v-2h4V9l4,4z")
    val FolderCopy = icon("M20,6h-8l-2,-2H4C2.9,4 2,4.9 2,6v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V8C22,6.9 21.1,6 20,6zM9,9h6v8H9zM10.5,10.5v5h3v-5z")
    val History = icon("M13,3a9,9 0,0 0,-9 9H1l4,4l4,-4H6a7,7 0,1 1,2.06 4.94l-1.42,1.42A9,9 0,1 0,13 3zM12,8v5l4.3,2.5l0.7,-1.2l-3.5,-2.1V8z")
    val Delete = icon("M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6zM19,4h-3.5l-1,-1h-5l-1,1H5v2h14z")
}
