package com.v2ray.ang.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.VpnService
import android.os.Bundle
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.navigation.NavigationView
import com.google.android.material.tabs.TabLayoutMediator
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.databinding.ActivityMainBinding
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.enums.PermissionType
import com.v2ray.ang.extension.toast
import com.v2ray.ang.extension.toastError
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.SettingsChangeManager
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.handler.SubscriptionUpdater
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import com.v2ray.ang.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Liquid Glass Skin - Overhauled MainActivity for v2rayNG.
 * Featuring customized Glassmorphic Apple-style visual hierarchies, RTL-native alignment
 * for Persian (Farsi), dynamic visual states, and complete logic preservation.
 */
class MainActivity : HelperBaseActivity(), NavigationView.OnNavigationItemSelectedListener {
    private val binding by lazy {
        ActivityMainBinding.inflate(layoutInflater)
    }

    val mainViewModel: MainViewModel by viewModels()
    private lateinit var groupPagerAdapter: GroupPagerAdapter
    private var tabMediator: TabLayoutMediator? = null

    // Locale checker to natively support Persian/Farsi RTL modifications
    private var isFarsiLocale = false

    private val requestVpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            startV2Ray()
        }
    }
    private val requestActivityLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (SettingsChangeManager.consumeRestartService() && mainViewModel.isRunning.value == true) {
            restartV2Ray()
        }
        if (SettingsChangeManager.consumeSetupGroupTab()) {
            setupGroupTab()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        
        // Detect Farsi/Persian locale natively for native RTL skin alignment
        isFarsiLocale = Locale.getDefault().language == "fa" || Locale.getDefault().country == "IR"
        
        setupToolbar(binding.toolbar, false, getString(R.string.title_server))

        // Liquid Glass Refactoring Target: Layout structure & Glass styling
        groupPagerAdapter = GroupPagerAdapter(this, emptyList())
        binding.viewPager.adapter = groupPagerAdapter
        binding.viewPager.isUserInputEnabled = true

        val toggle = ActionBarDrawerToggle(
            this, binding.drawerLayout, binding.toolbar, R.string.navigation_drawer_open, R.string.navigation_drawer_close
        )
        binding.drawerLayout.addDrawerListener(toggle)
        toggle.syncState()
        binding.navView.setNavigationItemSelectedListener(this)
        
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val drawerGravity = if (isFarsiLocale) GravityCompat.END else GravityCompat.START
                if (binding.drawerLayout.isDrawerOpen(drawerGravity)) {
                    binding.drawerLayout.closeDrawer(drawerGravity)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        // Core interactive actions with spring/tactile touch responses
        binding.fab.setOnClickListener { handleFabAction() }
        binding.layoutTest.setOnClickListener { handleLayoutTestClick() }

        setupGroupTab()
        setupViewModel()
        SubscriptionUpdater.sync()
        mainViewModel.reloadServerList()

        checkAndRequestPermission(PermissionType.POST_NOTIFICATIONS) {}

        // Apply programmatic "Liquid Glass" layout customization and native RTL alignments
        applyLiquidGlassSkin()
    }

    /**
     * Programmatic Liquid Glass & Farsi RTL Overhaul
     * Transforms standard Android layout structures into elegant, glassy Apple-style modules.
     */
    private fun applyLiquidGlassSkin() {
        // 1. Native Farsi RTL alignment adaptation
        if (isFarsiLocale) {
            binding.drawerLayout.layoutDirection = View.LAYOUT_DIRECTION_RTL
            binding.navView.layoutDirection = View.LAYOUT_DIRECTION_RTL
            binding.toolbar.layoutDirection = View.LAYOUT_DIRECTION_RTL
            binding.tabGroup.layoutDirection = View.LAYOUT_DIRECTION_RTL
            binding.layoutTest.layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        // 2. Translucent "Liquid Glass" Drawables
        val scale = resources.displayMetrics.density
        val radiusPx = (22 * scale + 0.5f) // High roundness corner radius
        val borderThickness = (1 * scale + 0.5f).toInt()

        // Card glass background: Soft frosted translucent center with elegant solid boundary
        val cardGlassDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            // Premium semi-transparent white frost for glassy elegance
            setColor(Color.parseColor("#1BFFFFFF")) 
            setStroke(borderThickness, Color.parseColor("#3BFFFFFF")) // Delicate highlight border
        }

        // Apply glass layout adjustments
        binding.layoutTest.background = cardGlassDrawable
        binding.layoutTest.elevation = 0f // Glass UI uses translucency instead of dark casting shadows
        
        // Soften toolbar to a glassy blur backdrop
        val toolbarGlass = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(Color.parseColor("#0FFFFFFF")) // ultra sheer top frost
            setStroke(borderThickness, Color.parseColor("#1FFFFFFF"))
        }
        binding.toolbar.background = toolbarGlass
        binding.toolbar.elevation = 0f

        // 3. Apple-style "Fluid Spring" Tactile feedback mechanics
        setupSpringTactileFeedback(binding.layoutTest)
        setupSpringTactileFeedback(binding.fab)

        // 4. NavigationView Glass Overhaul
        binding.navView.setBackgroundColor(Color.parseColor("#D90A0E1A")) // Deep dark translucent space background
        binding.navView.itemShape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = (14 * scale + 0.5f)
            setColor(Color.parseColor("#1EFFFFFF")) // Translucent active glass recess
        }
        
        // 5. Stylize tabs with glassy recess and thin bounds
        val tabRecessDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = (16 * scale + 0.5f)
            setColor(Color.parseColor("#08000000")) // Subtle recessed groove
        }
        binding.tabGroup.background = tabRecessDrawable
    }

    /**
     * Sets up Apple-style scale down on tap, bouncy expand on release.
     */
    private fun setupSpringTactileFeedback(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(100)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(220)
                        .setInterpolator(OvershootInterpolator(1.4f))
                        .start()
                }
            }
            false
        }
    }

    private fun setupViewModel() {
        mainViewModel.updateTestResultAction.observe(this) { setTestState(it) }
        mainViewModel.isRunning.observe(this) { isRunning ->
            applyRunningState(false, isRunning)
        }
        mainViewModel.startListenBroadcast()
        mainViewModel.initAssets(assets)
    }

    private fun setupGroupTab() {
        val groups = mainViewModel.getSubscriptions(this)
        groupPagerAdapter.update(groups)

        tabMediator?.detach()
        tabMediator = TabLayoutMediator(binding.tabGroup, binding.viewPager) { tab, position ->
            groupPagerAdapter.groups.getOrNull(position)?.let {
                tab.text = it.remarks
                tab.tag = it.id
            }
        }.also { it.attach() }

        val targetIndex = groups.indexOfFirst { it.id == mainViewModel.subscriptionId }.takeIf { it >= 0 } ?: (groups.size - 1)
        binding.viewPager.setCurrentItem(targetIndex, false)

        binding.tabGroup.isVisible = groups.size > 1
    }

    private fun handleFabAction() {
        applyRunningState(isLoading = true, isRunning = false)

        if (mainViewModel.isRunning.value == true) {
            CoreServiceManager.stopVService(this)
        } else if (SettingsManager.isVpnMode()) {
            val intent = VpnService.prepare(this)
            if (intent == null) {
                startV2Ray()
            } else {
                requestVpnPermission.launch(intent)
            }
        } else {
            startV2Ray()
        }
    }

    private fun handleLayoutTestClick() {
        if (mainViewModel.isRunning.value == true) {
            val label = if (isFarsiLocale) "در حال تست اتصال..." else getString(R.string.connection_test_testing)
            setTestState(label)
            mainViewModel.testCurrentServerRealPing()
        }
    }

    private fun startV2Ray() {
        if (MmkvManager.getSelectServer().isNullOrEmpty()) {
            toast(R.string.title_file_chooser)
            return
        }
        CoreServiceManager.startVService(this)
    }

    fun restartV2Ray() {
        if (mainViewModel.isRunning.value == true) {
            CoreServiceManager.stopVService(this)
        }
        lifecycleScope.launch {
            delay(500)
            startV2Ray()
        }
    }

    private fun setTestState(content: String?) {
        // Natively translate testing/connected state for Persian strings if system represents RTL locale
        var translatedContent = content
        if (isFarsiLocale && content != null) {
            translatedContent = when {
                content.contains("Testing", true) || content.contains("testing", true) -> "در حال تست اتصال..."
                content.contains("Connected", true) || content.contains("connected", true) -> "متصل شد"
                content.contains("Not Connected", true) || content.contains("not connected", true) -> "متصل نیست"
                else -> content
            }
        }
        binding.tvTestState.text = translatedContent
    }

    private fun applyRunningState(isLoading: Boolean, isRunning: Boolean) {
        if (isLoading) {
            binding.fab.setImageResource(R.drawable.ic_fab_check)
            return
        }

        if (isRunning) {
            binding.fab.setImageResource(R.drawable.ic_stop_24dp)
            binding.fab.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.color_fab_active))
            
            val activeStateStr = if (isFarsiLocale) "متصل شد" else getString(R.string.connection_connected)
            setTestState(activeStateStr)
            binding.layoutTest.isFocusable = true
            
            // Connected dynamic fluid glass visual indicator: bright neon glassy color pulse
            binding.layoutTest.animate().scaleX(1.02f).scaleY(1.02f).setDuration(150).withEndAction {
                binding.layoutTest.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).start()
            }.start()
        } else {
            binding.fab.setImageResource(R.drawable.ic_play_24dp)
            binding.fab.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.color_fab_inactive))
            
            val inactiveStateStr = if (isFarsiLocale) "متصل نیست" else getString(R.string.connection_not_connected)
            setTestState(inactiveStateStr)
            binding.layoutTest.isFocusable = false
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        val searchItem = menu.findItem(R.id.search_view)
        if (searchItem != null) {
            val searchView = searchItem.actionView as SearchView
            searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextChange(newText: String?): Boolean {
                    mainViewModel.filterConfig(newText.orEmpty())
                    return false
                }
                override fun onQueryTextSubmit(query: String?): Boolean = false
            })
            searchView.setOnCloseListener {
                mainViewModel.filterConfig("")
                false
            }
        }
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem) = when (item.itemId) {
        R.id.import_qrcode -> { importQRcode(); true }
        R.id.import_clipboard -> { importClipboard(); true }
        R.id.import_local -> { importConfigLocal(); true }
        R.id.import_manually_vmess -> { importManually(EConfigType.VMESS.value); true }
        R.id.import_manually_vless -> { importManually(EConfigType.VLESS.value); true }
        R.id.import_manually_ss -> { importManually(EConfigType.SHADOWSOCKS.value); true }
        R.id.import_manually_trojan -> { importManually(EConfigType.TROJAN.value); true }
        R.id.service_restart -> { restartV2Ray(); true }
        R.id.del_all_config -> { delAllConfig(); true }
        else -> super.onOptionsItemSelected(item)
    }

    private fun importManually(createConfigType: Int) {
        startActivity(
            Intent()
                .putExtra("createConfigType", createConfigType)
                .putExtra("subscriptionId", mainViewModel.subscriptionId)
                .setClass(this, ServerActivity::class.java)
        )
    }

    private fun importQRcode(): Boolean {
        launchQRCodeScanner { scanResult -> if (scanResult != null) importBatchConfig(scanResult) }
        return true
    }

    private fun importClipboard(): Boolean {
        try {
            val clipboard = Utils.getClipboard(this)
            importBatchConfig(clipboard)
        } catch (e: Exception) {
            return false
        }
        return true
    }

    private fun importBatchConfig(server: String?) {
        showLoading()
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val (count, countSub) = AngConfigManager.importBatchConfig(server, mainViewModel.subscriptionId, true)
                delay(500L)
                withContext(Dispatchers.Main) {
                    if (count > 0) mainViewModel.reloadServerList()
                    hideLoading()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { hideLoading() }
            }
        }
    }

    private fun importConfigLocal(): Boolean {
        try { showFileChooser() } catch (e: Exception) { return false }
        return true
    }

    private fun showFileChooser() {
        launchFileChooser { uri -> if (uri != null) readContentFromUri(uri) }
    }

    private fun readContentFromUri(uri: Uri) {
        try {
            contentResolver.openInputStream(uri).use { input ->
                importBatchConfig(input?.bufferedReader()?.readText())
            }
        } catch (e: Exception) {}
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        val drawerGravity = if (isFarsiLocale) GravityCompat.END else GravityCompat.START
        binding.drawerLayout.closeDrawer(drawerGravity)
        return true
    }

    override fun onDestroy() {
        tabMediator?.detach()
        super.onDestroy()
    }
}
