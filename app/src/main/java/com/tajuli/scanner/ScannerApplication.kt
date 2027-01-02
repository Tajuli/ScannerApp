package com.tajuli.scanner

import android.app.Application
import com.tajuli.scanner.data.MarketStore

class ScannerApplication : Application() {
    val markets by lazy { MarketStore(this) }
}
