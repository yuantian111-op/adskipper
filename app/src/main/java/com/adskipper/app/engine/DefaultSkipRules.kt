package com.adskipper.app.engine

/**
 * 瞬跳内置规则及推荐应用目录。
 *
 * 本文件不依赖 Android 平台，可以直接用于 JVM 单元测试。
 *
 * 规则持久化约定：
 *
 * 1. id 是稳定标识，不依赖列表顺序。
 * 2. 普通文本规则采用规范化后的完整文本匹配。
 * 3. 以 regex: 开头的文本规则采用完整正则匹配。
 * 4. ViewId 规则支持资源短名称及完整资源名称。
 * 5. 黑名单规则采用规范化后的包含匹配。
 *
 * 数据库初始化时应按 id 增量插入缺失规则，
 * 不应覆盖用户已经修改的规则配置。
 */
object DefaultSkipRules {

    internal const val REGEX_PREFIX = "regex:"

    /**
     * 内置规则集合。
     */
    val builtInRules: List<SkipRuleSpec> = buildList {
        add(
            SkipRuleSpec(
                id = "builtin.splash.text.skip",
                type = RuleType.SPLASH_TEXT,
                pattern = "跳过",
                priority = 180,
                description = "开屏广告跳过按钮"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.skip_ad",
                type = RuleType.SPLASH_TEXT,
                pattern = "跳过广告",
                priority = 200,
                description = "开屏广告跳过文案"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.click_skip",
                type = RuleType.SPLASH_TEXT,
                pattern = "点击跳过",
                priority = 190,
                description = "点击跳过按钮"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.close_ad",
                type = RuleType.SPLASH_TEXT,
                pattern = "关闭广告",
                priority = 200,
                description = "开屏广告关闭按钮"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.skip_ad_now",
                type = RuleType.SPLASH_TEXT,
                pattern = "立即跳过",
                priority = 185,
                description = "立即跳过按钮"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.skip_english",
                type = RuleType.SPLASH_TEXT,
                pattern = "Skip",
                priority = 180,
                description = "英文跳过按钮"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.skip_ad_english",
                type = RuleType.SPLASH_TEXT,
                pattern = "Skip Ad",
                priority = 200,
                description = "英文广告跳过按钮"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.text.skip_ads_english",
                type = RuleType.SPLASH_TEXT,
                pattern = "Skip Ads",
                priority = 200,
                description = "英文广告跳过按钮（复数）"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.regex.countdown_suffix",
                type = RuleType.SPLASH_TEXT,
                pattern = REGEX_PREFIX +
                    """^(?:跳过(?:广告)?|点击跳过|关闭广告)\s*(?:[|·:：-]\s*)?(?:[0-9]{1,2}\s*(?:s|秒)?|\(\s*[0-9]{1,2}\s*(?:s|秒)?\s*\))$""",
                priority = 210,
                description = "跳过文案后带倒计时"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.regex.countdown_prefix",
                type = RuleType.SPLASH_TEXT,
                pattern = REGEX_PREFIX +
                    """^(?:[0-9]{1,2}\s*(?:s|秒)?|\(\s*[0-9]{1,2}\s*(?:s|秒)?\s*\))\s*(?:[|·:：-]\s*)?(?:跳过(?:广告)?|点击跳过|关闭广告)$""",
                priority = 210,
                description = "倒计时后带跳过文案"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.regex.english_countdown_suffix",
                type = RuleType.SPLASH_TEXT,
                pattern = REGEX_PREFIX +
                    """^skip(?:\s*ads?)?\s*(?:[|·:：-]\s*)?(?:[0-9]{1,2}\s*s?|\(\s*[0-9]{1,2}\s*s?\s*\))$""",
                priority = 205,
                description = "英文跳过文案后带倒计时"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.regex.english_countdown_prefix",
                type = RuleType.SPLASH_TEXT,
                pattern = REGEX_PREFIX +
                    """^(?:[0-9]{1,2}\s*s?|\(\s*[0-9]{1,2}\s*s?\s*\))\s*(?:[|·:：-]\s*)?skip(?:\s*ads?)?$""",
                priority = 205,
                description = "倒计时后带英文跳过文案"
            )
        )

        add(
            SkipRuleSpec(
                id = "builtin.splash.regex.spaced_chinese",
                type = RuleType.SPLASH_TEXT,
                pattern = REGEX_PREFIX + """^跳\s+过(?:\s*广\s*告)?$""",
                priority = 175,
                description = "带字符间距的跳过文案"
            )
        )

        val splashViewIds = listOf(
            "tt_splash_skip_btn",
            "tt_splash_skip_tv",
            "tt_splash_skip",
            "tt_splash_skip_view",
            "tt_skip_ad_btn",
            "ksad_splash_skip_view",
            "ksad_skip_view",
            "ksad_splash_skip_btn",
            "ksad_splash_skip_text",
            "gdt_splash_skip",
            "gdt_splash_skip_btn",
            "gdt_skip_btn",
            "bd_splash_skip",
            "bd_splash_skip_btn",
            "baidu_splash_skip",
            "splash_skip",
            "splash_skip_btn",
            "splash_skip_tv",
            "splash_skip_view",
            "splash_skip_text",
            "splash_ad_skip",
            "splash_ad_skip_btn",
            "splash_ad_skip_view",
            "splash_close",
            "splash_close_btn",
            "splash_skip_container",
            "btn_splash_skip",
            "tv_splash_skip",
            "iv_splash_skip",
            "skip_btn",
            "btn_skip",
            "tv_skip",
            "ad_skip",
            "ad_skip_btn",
            "ad_skip_view",
            "ad_skip_text",
            "skip_view",
            "skip_text",
            "skip_ad",
            "skip_ad_btn",
            "skip_ad_view",
            "skip_container",
            "jump_btn",
            "btn_skip_ad",
            "tv_skip_ad"
        )

        splashViewIds.forEach { viewId ->
            val sdkSpecific = viewId.startsWith("tt_") ||
                viewId.startsWith("ksad_") ||
                viewId.startsWith("gdt_") ||
                viewId.startsWith("bd_") ||
                viewId.startsWith("baidu_")

            val splashSpecific = viewId.contains("splash")

            add(
                SkipRuleSpec(
                    id = "builtin.splash.view_id.$viewId",
                    type = RuleType.SPLASH_VIEW_ID,
                    pattern = viewId,
                    priority = when {
                        sdkSpecific -> 240
                        splashSpecific -> 220
                        else -> 180
                    },
                    description = "开屏广告控件：$viewId"
                )
            )
        }

        val popupViewIds = listOf(
            "tt_insert_dislike_icon_img",
            "tt_titlebar_close",
            "tt_video_ad_close",
            "tt_reward_full_skip",
            "ksad_interstitial_close",
            "ksad_end_close_btn",
            "ksad_ad_close",
            "gdt_close",
            "gdt_interstitial_close",
            "bd_ad_close",
            "interstitial_close",
            "close_ad_iv",
            "close_ad",
            "ad_close",
            "iv_ad_close",
            "popup_ad_close",
            "dialog_ad_close",
            "ad_dialog_close",
            "ad_close_btn",
            "btn_ad_close",
            "iv_close_ad",
            "ad_popup_close",
            "popup_ad_close_btn",
            "dialog_ad_close_btn",
            "ad_dialog_close_btn",
            "ad_close_view",
            "ad_close_icon",
            "close_ad_btn",
            "close_ad_view"
        )

        popupViewIds.forEach { viewId ->
            val sdkSpecific = viewId.startsWith("tt_") ||
                viewId.startsWith("ksad_") ||
                viewId.startsWith("gdt_") ||
                viewId.startsWith("bd_")

            add(
                SkipRuleSpec(
                    id = "builtin.popup.view_id.$viewId",
                    type = RuleType.POPUP_AD_VIEW_ID,
                    pattern = viewId,
                    priority = if (sdkSpecific) 200 else 160,
                    description = "广告弹窗关闭控件：$viewId"
                )
            )
        }

        val floatingPendantViewIds = listOf(
            "float_close",
            "iv_float_close",
            "btn_float_close",
            "close_float",
            "float_ad_close",
            "ad_float_close",
            "floating_close",
            "pendant_close",
            "iv_pendant_close",
            "close_pendant",
            "suspend_close",
            "drag_close",
            "bubble_close",
            "banner_close",
            "close_banner",
            "promo_close",
            "activity_float_close",
            "hongbao_close",
            "red_packet_close",
            "lottery_close",
            "widget_close"
        )

        floatingPendantViewIds.forEach { viewId ->
            add(
                SkipRuleSpec(
                    id = "builtin.popup.floating_view_id.$viewId",
                    type = RuleType.POPUP_AD_VIEW_ID,
                    pattern = viewId,
                    priority = 170,
                    description = "悬浮挂件广告关闭控件：$viewId"
                )
            )
        }

        val popupCloseTexts = linkedMapOf(
            "close_ad" to "关闭广告",
            "close_this_ad" to "关闭此广告",
            "close_current_ad" to "关闭当前广告",
            "skip_this_ad" to "跳过此广告",
            "block_ad" to "屏蔽广告",
            "hide_this_ad" to "不看此广告",
            "cruel_leave" to "残忍离开",
            "close_ad_english" to "Close Ad"
        )

        popupCloseTexts.forEach { (key, text) ->
            add(
                SkipRuleSpec(
                    id = "builtin.popup.text.$key",
                    type = RuleType.POPUP_AD_CLOSE_TEXT,
                    pattern = text,
                    priority = 140,
                    description = "广告弹窗关闭文案：$text"
                )
            )
        }

        val blocklistPhrases = linkedMapOf(
            "do_not_skip" to "不要跳过",
            "cannot_skip" to "不能跳过",
            "not_allowed_skip" to "不可跳过",
            "please_do_not_skip" to "请勿跳过",
            "no_skip" to "不跳过",
            "skip_this_step" to "跳过此步骤",
            "skip_current_step" to "跳过当前步骤",
            "skip_step" to "跳过步骤",
            "skip_guide" to "跳过引导",
            "skip_login" to "跳过登录",
            "skip_sign_in" to "跳过登陆",
            "skip_binding" to "跳过绑定",
            "skip_update" to "跳过更新",
            "skip_upgrade" to "跳过升级",
            "skip_check" to "跳过校验",
            "skip_verification" to "跳过验证",
            "skip_opening" to "跳过片头",
            "skip_ending" to "跳过片尾",
            "skip_beginning" to "跳过开头",
            "skip_intro" to "跳过前奏",
            "skip_real_name" to "跳过实名",
            "skip_settings" to "跳过设置",
            "skip_task" to "跳过任务",
            "skip_questionnaire" to "跳过问卷",
            "skip_payment" to "跳过支付",
            "skip_password" to "跳过密码",
            "ignore_and_skip" to "忽略并跳过",
            "skip_tutorial" to "跳过教程",
            "skip_registration" to "跳过注册",
            "skip_authorization" to "跳过授权",
            "skip_permission" to "跳过权限",
            "skip_privacy" to "跳过隐私",
            "skip_identity" to "跳过认证",
            "skip_face_verification" to "跳过人脸",
            "skip_security" to "跳过安全",
            "skip_backup" to "跳过备份",
            "skip_activation" to "跳过激活",
            "skip_installation" to "跳过安装",
            "skip_download" to "跳过下载",
            "skip_preference" to "跳过偏好",
            "skip_selection" to "跳过选择",
            "skip_video" to "跳过视频",
            "skip_episode" to "跳过本集",
            "skip_animation" to "跳过动画",
            "skip_story" to "跳过剧情",
            "skip_exam" to "跳过考试",
            "skip_question" to "跳过此题",
            "skip_step_english" to "Skip this step",
            "skip_intro_english" to "Skip Intro",
            "skip_tutorial_english" to "Skip Tutorial",
            "skip_login_english" to "Skip Login",
            "skip_verification_english" to "Skip Verification",
            "do_not_skip_english" to "Do not skip",
            "confirm_payment" to "确认支付",
            "pay_now" to "立即支付",
            "confirm_transfer" to "确认转账",
            "confirm_purchase" to "确认购买",
            "confirm_order" to "提交订单",
            "agree_authorization" to "同意授权",
            "allow_access" to "允许访问",
            "agree_privacy" to "同意隐私",
            "agree_and_continue" to "同意并继续",
            "confirm_login" to "确认登录",
            "confirm_delete" to "确认删除",
            "confirm_install" to "确认安装",
            "download_now" to "立即下载",
            "install_now" to "立即安装",
            "open_now" to "立即打开",
            "view_details" to "查看详情",
            "claim_now" to "立即领取"
        )

        blocklistPhrases.forEach { (key, phrase) ->
            add(
                SkipRuleSpec(
                    id = "builtin.blocklist.$key",
                    type = RuleType.BLOCKLIST_PHRASE,
                    pattern = phrase,
                    priority = 1000,
                    description = "防误触保护：$phrase"
                )
            )
        }
    }

    /**
     * 推荐应用目录。
     *
     * 目录仅用于本地应用识别及初始化推荐配置。
     * 包名保持 Android 实际包名的大小写。
     *
     * 是否允许执行跳过，仍由对应应用的 AppSkipPolicy 决定。
     */
    val recommendedAdApps: Map<String, String> = buildMap {
        put("com.ss.android.ugc.aweme", "抖音")
        put("com.smile.gifmaker", "快手")
        put("com.xingin.xhs", "小红书")
        put("tv.danmaku.bili", "哔哩哔哩")
        put("com.sina.weibo", "微博")
        put("com.zhihu.android", "知乎")
        put("com.taobao.taobao", "淘宝")
        put("com.jingdong.app.mall", "京东")
        put("com.xunmeng.pinduoduo", "拼多多")
        put("com.taobao.idlefish", "闲鱼")
        put("com.sankuai.meituan", "美团")
        put("me.ele", "饿了么")
        put("com.autonavi.minimap", "高德地图")
        put("com.baidu.BaiduMap", "百度地图")
        put("com.baidu.searchbox", "百度")
        put("com.ss.android.article.news", "今日头条")
        put("com.netease.cloudmusic", "网易云音乐")
        put("com.tencent.qqmusic", "QQ音乐")
        put("com.kugou.android", "酷狗音乐")
        put("cn.kuwo.player", "酷我音乐")
        put("com.qiyi.video", "爱奇艺")
        put("com.youku.phone", "优酷")
        put("com.tencent.qqlive", "腾讯视频")
        put("com.hunantv.imgo.activity", "芒果TV")
        put("ctrip.android.view", "携程")
        put("com.taobao.trip", "飞猪")
        put("com.Qunar", "去哪儿")
        put("com.MobileTicket", "铁路12306")
        put("com.sdu.didi.psnger", "滴滴出行")
        put("com.shizhuang.duapp", "得物")
        put("com.dianping.v1", "大众点评")
        put("com.douban.frodo", "豆瓣")
        put("com.ximalaya.ting.android", "喜马拉雅")
        put("com.dragon.read", "番茄小说")
        put("com.qidian.QDReader", "起点读书")
        put("cn.wps.moffice_eng", "WPS")
        put("com.xunlei.downloadprovider", "迅雷")
        put("com.hupu.games", "虎扑")
        put("com.quark.browser", "夸克")
        put("com.UCMobile", "UC浏览器")
        put("com.ss.android.auto", "懂车帝")
        put("com.wuba", "58同城")
        put("com.lianjia.beike", "贝壳找房")
        put("com.tencent.news", "腾讯新闻")
        put("com.netease.newsreader.activity", "网易新闻")
        put("com.sohu.newsclient", "搜狐新闻")
        put("com.ifeng.news2", "凤凰新闻")
        put("com.tencent.reading", "腾讯新闻极速版")
        put("com.ss.android.article.lite", "今日头条极速版")
        put("com.kuaishou.nebula", "快手极速版")
        put("com.ss.android.ugc.aweme.lite", "抖音极速版")
        put("com.android.browser", "系统浏览器")
        put("com.tencent.mtt", "QQ浏览器")
        put("com.baidu.netdisk", "百度网盘")
        put("com.alibaba.android.rimet", "钉钉")
        put("com.alibaba.wireless", "1688")
        put("com.achievo.vipshop", "唯品会")
        put("com.suning.mobile.ebuy", "苏宁易购")
        put("com.dangdang.buy2", "当当")
        put("com.taobao.movie.android", "淘票票")
        put("com.sankuai.movie", "猫眼")
        put("com.baidu.video", "百度视频")
        put("com.tencent.karaoke", "全民K歌")
        put("com.tencent.qqcomic", "腾讯动漫")
        put("com.chaozh.iReaderFree", "掌阅")
        put("com.jingdong.app.reader", "京东读书")
        put("com.moji.mjweather", "墨迹天气")
        put("com.cleanmaster.mguard_cn", "猎豹清理大师")
        put("com.cainiao.wireless", "菜鸟")
        put("com.taobao.ju.android", "聚划算")
        put("com.lemon.lv", "剪映")
        put("com.meitu.meiyancamera", "美颜相机")
        put("com.mt.mtxx.mtxx", "美图秀秀")
        put("com.keep", "Keep")
        put("com.yiche.autoeasy", "易车")
        put("com.cubic.autohome", "汽车之家")
        put("com.lianjia.apollo", "链家")
        put("com.anjuke.android.app", "安居客")
        put("com.tongcheng.android", "同程旅行")
        put("com.tencent.map", "腾讯地图")
    }

    /**
     * 无论应用策略如何配置，都不得执行自动跳过的包名。
     *
     * 此处使用规范化后的包名进行安全判断，
     * 不改变业务层保存的原始包名。
     */
    private val alwaysExcludedPackages = setOf(
        "android",
        "com.adskipper.app",
        "com.android.systemui",
        "com.android.settings",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.providers.settings",
        "com.android.keyguard",
        "com.android.phone",
        "com.android.incallui",
        "com.android.dialer",
        "com.android.emergency",
        "com.android.shell",
        "com.android.intentresolver",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.android.setupwizard",
        "com.google.android.setupwizard",
        "com.android.managedprovisioning",
        "com.android.certinstaller",
        "com.android.credentials",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.miui.securitycenter",
        "com.miui.securitycore",
        "com.miui.packageinstaller",
        "com.miui.permcenter",
        "com.miui.home",
        "com.vivo.permissionmanager",
        "com.vivo.secime.service",
        "com.vivo.systemui",
        "com.iqoo.secure",
        "com.oplus.safecenter",
        "com.coloros.safecenter",
        "com.coloros.securitypermission",
        "com.oppo.safe",
        "com.huawei.systemmanager",
        "com.huawei.securitymgr",
        "com.hihonor.systemmanager",
        "com.samsung.android.permissioncontroller",
        "com.samsung.android.honeyboard",
        "com.sohu.inputmethod.sogou",
        "com.baidu.input",
        "com.iflytek.inputmethod",
        "com.google.android.inputmethod.latin",
        "com.android.inputmethod.latin"
    )

    /**
     * 使用包名分段判断，避免简单的 contains("ime")
     * 将 time、timer 等普通应用包名错误排除。
     */
    private val excludedPackageSegments = setOf(
        "ime",
        "ime2",
        "input",
        "inputmethod",
        "inputmethods",
        "keyboard",
        "softkeyboard",
        "softinput",
        "launcher",
        "launcher2",
        "launcher3",
        "home",
        "homescreen",
        "systemui",
        "keyguard",
        "permissioncontroller",
        "packageinstaller",
        "setupwizard",
        "credentialmanager",
        "lockscreen"
    )

    /**
     * 判断目标包名是否属于永久排除范围。
     *
     * 包名为空、格式异常或属于系统敏感组件时，
     * 采用安全失败策略，直接排除。
     */
    fun isAlwaysExcludedPackage(packageName: String): Boolean {
        if (packageName.isBlank()) {
            return true
        }

        if (packageName != packageName.trim()) {
            return true
        }

        if (packageName.any { character ->
                !character.isLetterOrDigit() &&
                    character != '.' &&
                    character != '_'
            }
        ) {
            return true
        }

        val normalized = packageName.lowercase()

        if (normalized in alwaysExcludedPackages) {
            return true
        }

        if (
            normalized.startsWith("com.adskipper.app.") ||
            normalized.startsWith("com.android.settings.") ||
            normalized.startsWith("com.android.systemui.") ||
            normalized.startsWith("com.android.permissioncontroller.") ||
            normalized.startsWith("com.google.android.permissioncontroller.") ||
            normalized.startsWith("com.android.packageinstaller.") ||
            normalized.startsWith("com.google.android.packageinstaller.") ||
            normalized.startsWith("com.baidu.input.") ||
            normalized.startsWith("com.iflytek.inputmethod.") ||
            normalized.startsWith("com.sohu.inputmethod.")
        ) {
            return true
        }

        val segments = normalized.split('.')

        if (segments.any { it.isBlank() }) {
            return true
        }

        return segments.any { segment ->
            segment in excludedPackageSegments ||
                segment.contains("inputmethod") ||
                segment.contains("launcher") ||
                segment.contains("keyboard") ||
                segment.endsWith("_ime") ||
                segment.startsWith("ime_") ||
                segment.endsWith("pinyinime") ||
                segment.endsWith("latinime") ||
                segment.endsWith("secureime")
        }
    }
}
