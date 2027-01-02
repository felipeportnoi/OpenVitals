package tech.mmarca.openvitals.data.strap

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.time.Duration
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import org.openstrap.protocol.history.HistoryDataType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import tech.mmarca.openvitals.domain.strap.StrapBattery

/** Seals a secret with a key that never leaves the phone. */
interface SecretBox {
    fun seal(plain: ByteArray): String

    /** Null when what is sealed cannot be opened here any more. */
    fun open(sealed: String): ByteArray?
}

/** [SecretBox] on the Android Keystore: AES-GCM, the initialization vector kept before the text. */
class KeystoreSecretBox @Inject constructor() : SecretBox {

    override fun seal(plain: ByteArray): String {
        val cipher = Cipher.getInstance(Transformation).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain), Base64.NO_WRAP)
    }

    override fun open(sealed: String): ByteArray? = try {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        Cipher.getInstance(Transformation).run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TagBits, bytes, 0, IvBytes))
            doFinal(bytes, IvBytes, bytes.size - IvBytes)
        }
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(Provider).apply { load(null) }
        (store.getKey(Alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(Alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, Provider).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val Provider = "AndroidKeyStore"
        const val Alias = "helio_strap"
        const val Transformation = "AES/GCM/NoPadding"
        const val IvBytes = 12
        const val TagBits = 128
    }
}

/**
 * The direct reading of the Helio Strap: whether it is on, the strap's key and how far each type was
 * read. In a file of its own that no backup, export or sync carries: the key is the strap's password.
 */
@Singleton
class StrapSettings internal constructor(private val prefs: SharedPreferences, private val box: SecretBox) {

    @Inject
    constructor(@ApplicationContext context: Context, box: KeystoreSecretBox) :
        this(context.getSharedPreferences(PrefsFile, Context.MODE_PRIVATE), box)

    private val changes = MutableStateFlow(0)

    /** The battery the notification shows, again whenever it may have changed; null while there is nothing to show. */
    val notifiedBattery: Flow<StrapBattery?> = changes.map { battery?.takeIf { enabled && batteryNotification } }

    /** On only with a key at hand. */
    var enabled: Boolean
        get() = prefs.getBoolean(KeyEnabled, false) && hasKey
        set(value) = change { putBoolean(KeyEnabled, value) }

    /** Whether a notification keeps the strap's battery in sight. */
    var batteryNotification: Boolean
        get() = prefs.getBoolean(KeyBatteryNotification, true)
        set(value) = change { putBoolean(KeyBatteryNotification, value) }

    val hasKey: Boolean get() = prefs.contains(KeySecret)

    /** The end of the newest record a read brought. */
    var latestRecord: Instant?
        get() = prefs.getLong(KeyLatest, 0).takeIf { it > 0 }?.let(Instant::ofEpochSecond)
        set(value) = prefs.edit { putLong(KeyLatest, value?.epochSecond ?: 0) }

    /** When a read last began, whatever came of it. */
    var lastTry: Instant?
        get() = prefs.getLong(KeyLastTry, 0).takeIf { it > 0 }?.let(Instant::ofEpochSecond)
        set(value) = prefs.edit { putLong(KeyLastTry, value?.epochSecond ?: 0) }

    /** How full the strap's battery was at the last read that it answered. */
    var battery: StrapBattery?
        get() = prefs.getLong(KeyBatteryAt, 0).takeIf { it > 0 }?.let {
            StrapBattery(prefs.getInt(KeyBatteryPercent, 0), prefs.getBoolean(KeyBatteryCharging, false), Instant.ofEpochSecond(it))
        }
        set(value) = change {
            putInt(KeyBatteryPercent, value?.percent ?: 0)
            putBoolean(KeyBatteryCharging, value?.isCharging == true)
            putLong(KeyBatteryAt, value?.at?.epochSecond ?: 0)
        }

    /** The battery when it was low at a read not long ago, and nobody had put the strap to charge. */
    fun lowBattery(now: Instant): StrapBattery? = battery?.takeIf {
        enabled && it.percent <= LowBatteryPercent && !it.isCharging && it.at > now.minus(BatteryNewsLifetime)
    }

    fun saveKey(key: ByteArray) {
        val sealed = box.seal(key)
        prefs.edit { putString(KeySecret, sealed) }
    }

    fun key(): ByteArray? = prefs.getString(KeySecret, null)?.let(box::open)

    /** Forgets the key and how far the strap was read; the records already read stay. */
    fun forget() = change { clear() }

    private fun change(edit: SharedPreferences.Editor.() -> Unit) {
        prefs.edit(action = edit)
        changes.update { it + 1 }
    }

    fun nextStart(type: HistoryDataType): Long? = prefs.getLong(cursorKey(type), 0).takeIf { it > 0 }

    fun setNextStarts(starts: Map<HistoryDataType, Long>) =
        prefs.edit { starts.forEach { (type, start) -> putLong(cursorKey(type), start) } }

    /** The codes of what the strap said it can give; null before it was asked, or when it did not say. */
    var announced: Set<Int>?
        get() = prefs.getStringSet(KeyAnnounced, null)?.mapNotNullTo(mutableSetOf()) { it.toIntOrNull() }
        set(value) = prefs.edit { putStringSet(KeyAnnounced, value?.mapTo(mutableSetOf()) { it.toString() }) }

    /** Whether the workouts of the first days were read for the strap's own figures, which older versions passed over. */
    var hasWorkoutEffects: Boolean
        get() = prefs.getBoolean(KeyWorkoutEffects, false)
        set(value) = prefs.edit { putBoolean(KeyWorkoutEffects, value) }

    private fun cursorKey(type: HistoryDataType) = "next_${type.code}"

    internal companion object {
        const val PrefsFile = "helio_strap"
        const val KeyEnabled = "enabled"
        const val KeySecret = "key_sealed"
        const val KeyAnnounced = "announced"
        const val KeyWorkoutEffects = "workout_effects"
        const val KeyLatest = "latest_record"
        const val KeyLastTry = "last_try"
        const val KeyBatteryNotification = "battery_notification"
        const val KeyBatteryPercent = "battery_percent"
        const val KeyBatteryCharging = "battery_charging"
        const val KeyBatteryAt = "battery_at"
        const val LowBatteryPercent = 20
        val BatteryNewsLifetime: Duration = Duration.ofHours(24)
    }
}

/** The strap's key as pasted: 32 hexadecimal digits, spaces and a leading 0x allowed. Null for anything else. */
fun parseStrapKey(text: String): ByteArray? {
    val digits = text.filterNot { it.isWhitespace() }.removePrefix("0x").removePrefix("0X")
    if (digits.length != 32 || digits.any { it.digitToIntOrNull(16) == null }) return null
    return digits.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
