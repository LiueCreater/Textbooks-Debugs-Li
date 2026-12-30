package textbooks.debugs.li.ui.compliance

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import textbooks.debugs.li.R
import textbooks.debugs.li.data.prefs.PrefsRepository
import textbooks.debugs.li.databinding.ActivityComplianceBinding
import textbooks.debugs.li.core.model.CrawlSettings
import textbooks.debugs.li.core.net.HttpFactory
import textbooks.debugs.li.core.parse.RobotsChecker
import textbooks.debugs.li.ui.main.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 启动合规页：免责声明全文 + 勾选同意；进入时异步检查 robots.txt（仅提示，不阻断）。
 * 已同意则直接跳转 MainActivity。
 */
class ComplianceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityComplianceBinding
    private lateinit var prefs: PrefsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsRepository(this)

        if (prefs.complianceAccepted) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        binding = ActivityComplianceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.agreeButton.isEnabled = false
        binding.agreeCheckBox.setOnCheckedChangeListener { _, checked ->
            binding.agreeButton.isEnabled = checked
        }
        binding.agreeButton.setOnClickListener {
            prefs.complianceAccepted = true
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        checkRobots()
    }

    private fun checkRobots() {
        binding.robotsStatus.text = getString(R.string.robots_checking)
        lifecycleScope.launch(Dispatchers.IO) {
            val settings = CrawlSettings()
            val client = HttpFactory.create(settings)
            val result = RobotsChecker.check(client, "https://www.wodushu.com/")
            withContext(Dispatchers.Main) {
                val label = when (result.allowed) {
                    true -> getString(R.string.robots_allowed)
                    false -> getString(R.string.robots_disallowed)
                    null -> getString(R.string.robots_unknown)
                }
                binding.robotsStatus.text = label
                binding.robotsRaw.text =
                    result.raw.take(300).ifBlank { result.message }
            }
        }
    }
}
