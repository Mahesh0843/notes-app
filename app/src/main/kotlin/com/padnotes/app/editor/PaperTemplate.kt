package com.padnotes.app.editor

/** What is printed on the paper. [key] is what the database stores, so it must never change. */
enum class PaperTemplate(val key: String) {
    BLANK("blank"),
    RULED("ruled"),
    GRID("grid"),
    DOTTED("dotted"),
    ;

    companion object {
        /** An unknown template, from a newer version of the app, is shown as blank paper. */
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: BLANK
    }
}
