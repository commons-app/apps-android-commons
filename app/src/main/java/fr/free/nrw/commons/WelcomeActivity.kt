package fr.free.nrw.commons

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import fr.free.nrw.commons.databinding.ActivityWelcomeBinding
import fr.free.nrw.commons.databinding.PopupForCopyrightBinding
import fr.free.nrw.commons.kvstore.firstRun
import fr.free.nrw.commons.quiz.QuizActivity
import fr.free.nrw.commons.theme.BaseActivity
import fr.free.nrw.commons.utils.ConfigUtils.isBetaFlavour
import fr.free.nrw.commons.utils.applyEdgeToEdgeAllInsets

class WelcomeActivity : BaseActivity() {
    private var binding: ActivityWelcomeBinding? = null
    private var isQuiz = false
    private var isWarningDialogDismissed = false

    /**
     * Initialises exiting fields and dependencies
     *
     * @param savedInstanceState WelcomeActivity bundled data
     */
    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            isWarningDialogDismissed = savedInstanceState.getBoolean("warning_dismissed", false)
        }
        binding = ActivityWelcomeBinding.inflate(layoutInflater)
        applyEdgeToEdgeAllInsets(binding!!.welcomePager.rootView)
        setContentView(binding!!.root)

        isQuiz = intent?.extras?.getBoolean("isQuiz", false) ?: false

        // Enable skip button if beta flavor
        if (isBetaFlavour) {
            binding!!.finishTutorialButton.visibility = View.VISIBLE
            if (!isWarningDialogDismissed) {
                val copyrightBinding = PopupForCopyrightBinding.inflate(layoutInflater)

                val dialog =
                    AlertDialog
                        .Builder(this)
                        .setView(copyrightBinding.root)
                        .setCancelable(false)
                        .create()
                dialog.show()

                copyrightBinding.buttonOk.setOnClickListener { v: View? ->
                    dialog.dismiss()
                    isWarningDialogDismissed = true
                }
            }
        }

        val adapter = WelcomePagerAdapter()
        binding!!.welcomePager.adapter = adapter
        binding!!.welcomePagerIndicator.setViewPager(binding!!.welcomePager)
        binding!!.finishTutorialButton.setOnClickListener { v: View? -> finishTutorial() }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (binding!!.welcomePager.currentItem != 0) {
                        binding!!.welcomePager.setCurrentItem(binding!!.welcomePager.currentItem - 1, true)
                    } else {
                        if (defaultKvStore.firstRun) {
                            finishAffinity()
                        } else {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                            isEnabled = true
                        }
                    }
                }
            },
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("warning_dismissed", isWarningDialogDismissed)
    }

    public override fun onDestroy() {
        if (isQuiz) {
            startActivity(Intent(this, QuizActivity::class.java))
        }
        super.onDestroy()
    }

    fun finishTutorial() {
        defaultKvStore.firstRun = false
        finish()
    }
}

fun Context.startWelcome() {
    startActivity(Intent(this, WelcomeActivity::class.java))
}
