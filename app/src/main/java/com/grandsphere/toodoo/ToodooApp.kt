package com.grandsphere.toodoo

import android.app.Application
import com.grandsphere.toodoo.data.ToodooRepository

class ToodooApp : Application() {
    val repository: ToodooRepository by lazy { ToodooRepository(this) }

    companion object {
        fun repo(app: Application): ToodooRepository = (app as ToodooApp).repository
    }
}
