package app.fonte

import android.content.res.Resources
import java.io.IOException

/**
 * A message from a string resource, so that it follows the system language. Code with no Context (checks, gates,
 * installs) throws it; [text] resolves the resource when the message is stored or shown.
 */
class UserError(val id: Int, vararg val args: Any?) : IOException() {
    val text: String
        get() = Text.get(id, *args.map { if (it is UserError) it.text else it }.toTypedArray())

    override val message: String get() = text
}

/**
 * String resources for code outside Compose. [FonteApp] sets the application's resources once. JVM unit tests have
 * no resources: [TestStrings] installs a lookup that reads the default `strings.xml`.
 */
object Text {
    interface Lookup {
        fun get(id: Int, vararg args: Any?): String
        fun plural(id: Int, count: Int, vararg args: Any?): String
    }

    @Volatile private var lookup: Lookup? = null

    fun init(resources: Resources) {
        lookup = object : Lookup {
            override fun get(id: Int, vararg args: Any?): String =
                if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)

            override fun plural(id: Int, count: Int, vararg args: Any?): String =
                resources.getQuantityString(id, count, count, *args)
        }
    }

    internal fun setLookupForTests(lookup: Lookup?) {
        this.lookup = lookup
    }

    fun get(id: Int, vararg args: Any?): String =
        (lookup ?: error("Text is not initialized")).get(id, *args)

    fun plural(id: Int, count: Int, vararg args: Any?): String =
        (lookup ?: error("Text is not initialized")).plural(id, count, *args)
}
