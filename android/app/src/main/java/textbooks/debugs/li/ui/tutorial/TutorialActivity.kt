package textbooks.debugs.li.ui.tutorial

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import textbooks.debugs.li.databinding.ActivityTutorialBinding

/**
 * 选择器教程：纯原生离线页面（ScrollView + TextView），不发起网络请求、不使用 WebView。
 * 字段说明覆盖选择器配置的全部 8 个字段、检查定位方法、测试验证与常见报错排查。
 */
class TutorialActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTutorialBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTutorialBinding.inflate(layoutInflater)
        setContentView(binding.root)
    }
}
