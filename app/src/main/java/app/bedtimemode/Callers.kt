package app.bedtimemode

import android.Manifest
import android.app.Notification
import android.app.Person
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

/** Whose calls ring through, or whose messages get through, during bedtime. */
enum class CallsFrom(val label: String, val needsContacts: Boolean = false) {
    NOBODY("Nobody"),
    STARRED("Starred contacts", needsContacts = true),
    CHOSEN("Chosen contacts"),
    CONTACTS("All contacts", needsContacts = true),
}

/** A contact picked in the app. Picking needs no permission: the number is read from the pick. */
data class ChosenContact(val name: String, val number: String, val lookup: String?) {
    fun toJson(): JSONObject = JSONObject().put("name", name).put("number", number).put("lookup", lookup ?: "")

    companion object {
        fun listFrom(json: String?): List<ChosenContact> = runCatching {
            val a = JSONArray(json ?: "[]")
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                ChosenContact(o.getString("name"), o.getString("number"), o.optString("lookup").ifEmpty { null })
            }
        }.getOrDefault(emptyList())

        fun listToJson(list: List<ChosenContact>): String = JSONArray(list.map { it.toJson() }).toString()
    }
}

/**
 * Who is calling, from a call notification: the phone app gives the number (`tel:`) and the
 * contact link; messaging apps usually give only a name. Checked against [CallsFrom].
 */
object Callers {
    /** What a call notification says about the caller. */
    data class Caller(val numbers: List<String>, val lookupUris: List<Uri>, val names: List<String>)

    fun of(sbn: StatusBarNotification): Caller {
        val ex = sbn.notification.extras
        val people = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ex.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)?.let(::add)
                ex.getParcelableArrayList(Notification.EXTRA_PEOPLE_LIST, Person::class.java)?.let(::addAll)
            } else {
                @Suppress("DEPRECATION") (ex.getParcelable(Notification.EXTRA_CALL_PERSON) as? Person)?.let(::add)
                @Suppress("DEPRECATION") ex.getParcelableArrayList<Person>(Notification.EXTRA_PEOPLE_LIST)?.let(::addAll)
            }
        }
        val uris = people.mapNotNull { it.uri }
        val numbers = uris.filter { it.startsWith("tel:") }.map { Uri.decode(it.removePrefix("tel:")) }
        val lookups = uris.filter { it.startsWith("content://com.android.contacts/") }.map(Uri::parse)
        val names = (people.mapNotNull { it.name?.toString() } +
            listOfNotNull(ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()))
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return Caller(numbers, lookups, names)
    }

    fun hasContactsPermission(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Whether this caller may ring through. Without the Contacts permission only [CallsFrom.CHOSEN] can match. */
    fun allowed(ctx: Context, p: Prefs, c: Caller): Boolean = allowed(ctx, p.callsFrom, p.chosenContacts, c)

    /** Same rule for any "from" setting (calls, messages). */
    fun allowed(ctx: Context, from: CallsFrom, chosen: List<ChosenContact>, c: Caller): Boolean = when (from) {
        CallsFrom.NOBODY -> false
        CallsFrom.CHOSEN -> chosen.any { matches(it, c) }
        CallsFrom.STARRED -> hasContactsPermission(ctx) && runCatching { lookup(ctx, c) == true }.getOrDefault(false)
        CallsFrom.CONTACTS -> hasContactsPermission(ctx) && runCatching { lookup(ctx, c) != null }.getOrDefault(false)
    }

    /** By number, then contact link, then name (messaging apps give only a name). */
    fun matches(chosen: ChosenContact, c: Caller): Boolean =
        c.numbers.any { sameNumber(it, chosen.number) } ||
            (chosen.lookup != null && c.lookupUris.any { chosen.lookup in it.pathSegments }) ||
            c.names.any { it.equals(chosen.name.trim(), ignoreCase = true) }

    /**
     * Same phone number, ignoring formatting and the country prefix: "+65 8123 4567" and
     * "81234567" match. Compares the last 8 digits; short numbers (under 6 digits) must be equal.
     */
    fun sameNumber(a: String, b: String): Boolean {
        val x = a.filter(Char::isDigit)
        val y = b.filter(Char::isDigit)
        if (x.length < 6 || y.length < 6) return x.isNotEmpty() && x == y
        val n = minOf(8, x.length, y.length)
        return x.takeLast(n) == y.takeLast(n)
    }

    /** Looks the caller up in Contacts: null = not a contact, true / false = starred or not. */
    private fun lookup(ctx: Context, c: Caller): Boolean? {
        val cr = ctx.contentResolver
        val starred = ContactsContract.Contacts.STARRED
        var found: Boolean? = null
        fun take(uri: Uri, sel: String? = null, args: Array<String>? = null) {
            cr.query(uri, arrayOf(starred), sel, args, null)?.use { cur ->
                while (cur.moveToNext()) found = (found == true) || cur.getInt(0) == 1
            }
        }
        for (u in c.lookupUris) take(u)
        for (n in c.numbers) take(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(n)))
        if (found == null) {
            for (name in c.names) take(ContactsContract.Contacts.CONTENT_URI, "${ContactsContract.Contacts.DISPLAY_NAME} = ? COLLATE NOCASE", arrayOf(name))
        }
        return found
    }
}
