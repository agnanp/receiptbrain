package com.example.receiptbrain.ui.common

import java.text.NumberFormat
import java.util.Locale

object CurrencyFormat {
    fun format(currency: String, amount: Long): String {
        val code = currency.trim().uppercase(Locale.US).ifEmpty { "IDR" }
        val formatter = if (code == "IDR") {
            NumberFormat.getIntegerInstance(Locale("id", "ID"))
        } else {
            NumberFormat.getIntegerInstance(Locale.US)
        }
        val prefix = if (code == "IDR") "Rp" else code
        return "$prefix ${formatter.format(amount)}"
    }
}
