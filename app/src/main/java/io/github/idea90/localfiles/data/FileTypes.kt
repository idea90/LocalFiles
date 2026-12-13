package io.github.idea90.localfiles.data

import android.webkit.MimeTypeMap
import java.io.File
import java.util.Locale

enum class Kind { Folder, Image, Video, Audio, Text, Pdf, Archive, Apk, Other }

object FileTypes {
    private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")
    private val video = setOf("mp4", "m4v", "mkv", "webm", "3gp", "3g2", "mov", "avi", "ts", "flv")
    private val audio = setOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "amr", "mka", "weba", "mid", "midi")
    private val text = setOf(
        "txt", "text", "md", "markdown", "log", "csv", "tsv", "json", "xml", "html", "htm", "css", "js", "mjs", "ts",
        "tsx", "jsx", "kt", "kts", "java", "py", "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "rb", "php", "sh",
        "bash", "zsh", "bat", "cmd", "ps1", "yml", "yaml", "toml", "ini", "cfg", "conf", "properties", "gradle",
        "sql", "srt", "vtt", "lrc", "tex", "svg", "lua", "qml", "nix", "env", "gitignore", "rc",
    )
    private val archive = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")

    fun ext(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun kindOf(file: File): Kind = if (file.isDirectory) Kind.Folder else kindOfName(file.name)

    fun kindOfName(name: String): Kind = when (ext(name)) {
        in image -> Kind.Image
        in video -> Kind.Video
        in audio -> Kind.Audio
        in text -> Kind.Text
        "pdf" -> Kind.Pdf
        in archive -> Kind.Archive
        "apk" -> Kind.Apk
        else -> Kind.Other
    }

    fun kindOfMime(mime: String?): Kind = when {
        mime == null -> Kind.Other
        mime.startsWith("image/") -> Kind.Image
        mime.startsWith("video/") -> Kind.Video
        mime.startsWith("audio/") -> Kind.Audio
        mime.startsWith("text/") -> Kind.Text
        mime == "application/pdf" -> Kind.Pdf
        else -> Kind.Other
    }

    fun mimeOf(name: String): String {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext(name))?.let { return it }
        return when (kindOfName(name)) {
            Kind.Text -> "text/plain"
            Kind.Image -> "image/*"
            Kind.Video -> "video/*"
            Kind.Audio -> "audio/*"
            Kind.Pdf -> "application/pdf"
            Kind.Apk -> "application/vnd.android.package-archive"
            else -> "*/*"
        }
    }
}
