package dev.tnxport.android

/** The TrophyNX rules engine (engine/src/jni_bridge.cpp). Every call is serialized on the native side. */
object NativeEngine {
    init { System.loadLibrary("trophynx") }

    /** Creates the engine. Returns JSON: {"lists": n, "errors": "..."} */
    @JvmStatic external fun init(dataDir: String, keysDir: String, listDirs: Array<String>): String
    /** "0100F2C0115B6000" when the folder name starts with a title id, else "" */
    @JvmStatic external fun titleIdFromFolder(name: String): String
    @JvmStatic external fun hasList(titleId: String): Boolean
    @JvmStatic external fun gameName(titleId: String): String
    /** Reads a save folder and unlocks what is met. JSON: known, status, total, unlocked, new[], debug[] */
    @JvmStatic external fun scan(titleId: String, saveDir: String): String
    /** A game's achievements with their state. JSON: title_id, name, achievements[] */
    @JvmStatic external fun gameJson(titleId: String): String
    /** Forgets the unlocks of one game ("" = all) so they unlock and pop up again. Returns how many. */
    @JvmStatic external fun resetUnlocks(titleId: String): Int
}
