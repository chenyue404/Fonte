package app.fonte

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Reads an Android `strings.xml` (strings and plurals) for the JVM tests. */
object StringsXml {
    class Entry(val text: String, val translatable: Boolean)

    class Content(val strings: Map<String, Entry>, val plurals: Map<String, Map<String, String>>)

    fun read(file: File): Content {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val strings = LinkedHashMap<String, Entry>()
        val plurals = LinkedHashMap<String, Map<String, String>>()
        val nodes = root.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            val name = e.getAttribute("name")
            when (e.tagName) {
                "string" -> strings[name] = Entry(unescape(e.textContent), e.getAttribute("translatable") != "false")
                "plurals" -> {
                    val items = LinkedHashMap<String, String>()
                    val children = e.childNodes
                    for (j in 0 until children.length) {
                        val item = children.item(j) as? Element ?: continue
                        if (item.tagName == "item") items[item.getAttribute("quantity")] = unescape(item.textContent)
                    }
                    plurals[name] = items
                }
            }
        }
        return Content(strings, plurals)
    }

    /** The default English strings.xml: the module directory, or the project root, whichever is the working directory. */
    fun defaultFile(): File {
        val relative = "src/main/res/values/strings.xml"
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            for (file in listOf(File(dir, relative), File(dir, "app/$relative"))) {
                if (file.isFile) return file
            }
            dir = dir.parentFile
        }
        error("Default strings.xml not found from ${System.getProperty("user.dir")}")
    }

    private fun unescape(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                when (val next = text[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }
}

/**
 * Installs English strings in [Text] for JVM tests, where no Android resources exist. The text and the resource names
 * come from `res/values/strings.xml`; the resource IDs come from the generated R class.
 */
object TestStrings {
    private val strings = HashMap<Int, String>()
    private val plurals = HashMap<Int, Map<String, String>>()

    init {
        val content = StringsXml.read(StringsXml.defaultFile())
        for (field in R.string::class.java.fields) {
            if (field.type != Int::class.javaPrimitiveType) continue
            content.strings[field.name]?.let { strings[field.getInt(null)] = it.text }
        }
        for (field in R.plurals::class.java.fields) {
            if (field.type != Int::class.javaPrimitiveType) continue
            content.plurals[field.name]?.let { plurals[field.getInt(null)] = it }
        }
    }

    fun install() {
        Text.setLookupForTests(object : Text.Lookup {
            override fun get(id: Int, vararg args: Any?): String {
                val template = strings[id] ?: error("No string resource for test id $id")
                return format(template, args)
            }

            override fun plural(id: Int, count: Int, vararg args: Any?): String {
                val items = plurals[id] ?: error("No plural resource for test id $id")
                val template = items[if (count == 1) "one" else "other"] ?: items["other"] ?: error("No plural text for $id")
                return format(template, arrayOf(count, *args))
            }
        })
    }

    private fun format(template: String, args: Array<out Any?>): String =
        if (args.isEmpty()) template else java.util.Locale.ROOT.let { String.format(it, template, *args) }
}
