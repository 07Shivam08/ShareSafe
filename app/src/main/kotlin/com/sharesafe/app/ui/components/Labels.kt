package com.sharesafe.app.ui.components

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.platform.LocalResources
import com.sharesafe.app.R
import com.sharesafe.app.data.pipeline.Stage
import com.sharesafe.app.domain.MaskStyle
import com.sharesafe.app.domain.detectors.Region
import com.sharesafe.app.domain.model.Category
import com.sharesafe.app.domain.model.SensitiveType

/*
 * Translatable names for domain enums. domain/ stays plain Kotlin (its English labels are used by
 * tests and logs); the UI always shows these string resources instead.
 */

@StringRes
fun Category.labelRes(): Int = when (this) {
    Category.CARD -> R.string.category_card
    Category.ACCOUNT -> R.string.category_account
    Category.ID -> R.string.category_id
    Category.NAME -> R.string.category_name
    Category.OTP -> R.string.category_otp
    Category.CONTACT -> R.string.category_contact
    Category.ADDRESS -> R.string.category_address
    Category.FACE -> R.string.category_face
    Category.QR -> R.string.category_qr
    Category.OTHER -> R.string.category_other
}

@StringRes
fun SensitiveType.labelRes(): Int = when (this) {
    SensitiveType.CARD_NUMBER -> R.string.type_card_number
    SensitiveType.IBAN -> R.string.type_iban
    SensitiveType.ROUTING_NUMBER -> R.string.type_routing_number
    SensitiveType.ACCOUNT_NUMBER -> R.string.type_account_number
    SensitiveType.IFSC -> R.string.type_ifsc
    SensitiveType.UPI_ID -> R.string.type_upi_id
    SensitiveType.SSN -> R.string.type_ssn
    SensitiveType.AADHAAR -> R.string.type_aadhaar
    SensitiveType.PAN -> R.string.type_pan
    SensitiveType.PASSPORT_OR_ID -> R.string.type_passport_or_id
    SensitiveType.ID_NUMBER -> R.string.type_id_number
    SensitiveType.PERSON_NAME -> R.string.type_person_name
    SensitiveType.OTP -> R.string.type_otp
    SensitiveType.PHONE -> R.string.type_phone
    SensitiveType.EMAIL -> R.string.type_email
    SensitiveType.ADDRESS -> R.string.type_address
    SensitiveType.FACE -> R.string.type_face
    SensitiveType.PAYMENT_QR -> R.string.type_payment_qr
    SensitiveType.QR_CODE -> R.string.type_qr_code
    SensitiveType.BARCODE -> R.string.type_barcode
    SensitiveType.TRACKING_NUMBER -> R.string.type_tracking_number
    SensitiveType.MONEY -> R.string.type_money
    SensitiveType.TRANSACTION_REF -> R.string.type_transaction_ref
    SensitiveType.MANUAL -> R.string.type_manual
}

@StringRes
fun Region.labelRes(): Int = when (this) {
    Region.US -> R.string.region_us
    Region.EU -> R.string.region_eu
    Region.IN -> R.string.region_in
}

@StringRes
fun MaskStyle.labelRes(): Int = when (this) {
    MaskStyle.BLACK -> R.string.mask_style_black
    MaskStyle.BRAND -> R.string.mask_style_brand
    MaskStyle.LABELLED -> R.string.mask_style_labelled
    MaskStyle.MOSAIC -> R.string.mask_style_mosaic
    MaskStyle.FROSTED -> R.string.mask_style_frosted
    MaskStyle.MARKER -> R.string.mask_style_marker
    MaskStyle.ERASE -> R.string.mask_style_erase
}

@StringRes
fun Stage.labelRes(): Int = when (this) {
    Stage.DECODING -> R.string.stage_decoding
    Stage.READING_TEXT -> R.string.stage_reading_text
    Stage.CHECKING -> R.string.stage_checking
    Stage.LOOKING -> R.string.stage_looking
    Stage.DONE -> R.string.stage_done
}

/** Text chosen outside composition (a ViewModel) and turned into a string by the UI. */
@Immutable
sealed interface UiText {
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plural(@PluralsRes val id: Int, val count: Int) : UiText
    /** Already-final text that has no resource, e.g. an exception message on the developer screen. */
    data class Raw(val text: String) : UiText

    fun resolve(res: Resources): String = when (this) {
        is Res -> if (args.isEmpty()) res.getString(id) else res.getString(id, *args.toTypedArray())
        is Plural -> res.getQuantityString(id, count, count)
        is Raw -> text
    }
}

@Composable
fun UiText.resolve(): String = resolve(LocalResources.current)
