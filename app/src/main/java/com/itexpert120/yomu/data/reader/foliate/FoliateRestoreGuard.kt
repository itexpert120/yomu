package com.itexpert120.yomu.data.reader.foliate

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentFactory
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.itexpert120.yomu.core.reader.ReaderRestoreGuard
import javax.inject.Inject

/**
 * Lets an activity saved with a book open be re-created. Its saved state names the class of the
 * fragment that held the page, which may not exist any more: an update can come between saving and
 * restoring, and another version may have shown books with another fragment (Readium's, once) or
 * have had this one's name shortened differently. A name that can't be loaded gets an empty
 * [FoliateHostFragment]; either way the restored fragment has no page and is removed before the
 * activity starts, and the reader hosts a fresh one.
 */
class FoliateRestoreGuard @Inject constructor() : ReaderRestoreGuard {
    override fun install(activity: FragmentActivity) {
        activity.supportFragmentManager.fragmentFactory = object : FragmentFactory() {
            override fun instantiate(classLoader: ClassLoader, className: String): Fragment = try {
                super.instantiate(classLoader, className)
            } catch (_: Fragment.InstantiationException) {
                FoliateHostFragment()
            }
        }
        activity.lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                // Dispatched after onCreate (fragments restored), before onStart.
                override fun onCreate(owner: LifecycleOwner) {
                    owner.lifecycle.removeObserver(this)
                    val fragments = activity.supportFragmentManager
                    fragments.fragments.filterIsInstance<FoliateHostFragment>().forEach {
                        fragments.beginTransaction().remove(it).commitNowAllowingStateLoss()
                    }
                }
            },
        )
    }
}
