package com.joking.ximora.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenModelTest {

    private fun node(
        index: Int,
        text: String = "",
        desc: String = "",
        hint: String = "",
        className: String = "TextView",
        clickable: Boolean = false,
        longClickable: Boolean = false,
        editable: Boolean = false,
        scrollable: Boolean = false,
        checkable: Boolean = false,
        checked: Boolean = false,
        password: Boolean = false,
        depth: Int = 0,
        path: List<Int> = emptyList(),
        labelTotal: Int = 0,
        enabled: Boolean = true,
        focused: Boolean = false,
        selected: Boolean = false,
    ) = UiNode(
        index = index,
        path = path,
        className = className,
        viewId = "",
        text = text,
        desc = desc,
        hint = hint,
        labelTotal = labelTotal,
        left = 0, top = 0, right = 100, bottom = 50,
        clickable = clickable,
        longClickable = longClickable,
        editable = editable,
        scrollable = scrollable,
        checkable = checkable,
        checked = checked,
        enabled = enabled,
        focused = focused,
        selected = selected,
        password = password,
        depth = depth,
    )

    private fun snapshot(nodes: List<UiNode>) = ScreenSnapshot(
        packageName = "com.example.app",
        appLabel = "示例应用",
        activityName = "MainActivity",
        nodes = nodes,
        capturedAt = 0L,
        screenWidth = 1080,
        screenHeight = 2400,
    )

    @Test
    fun `角色按控件语义判定而非原始类名`() {
        assertEquals("输入框", node(0, editable = true, className = "EditText").role())
        assertEquals("密码框", node(0, editable = true, password = true, className = "EditText").role())
        assertEquals("开关", node(0, checkable = true, className = "SwitchCompat").role())
        assertEquals("复选框", node(0, checkable = true, className = "AppCompatCheckBox").role())
        assertEquals("单选", node(0, checkable = true, className = "RadioButton").role())
        assertEquals("按钮", node(0, className = "MaterialButton").role())
        assertEquals("图片", node(0, className = "ImageView").role())
        assertEquals("文本", node(0, className = "TextView").role())
        assertEquals("列表", node(0, scrollable = true, className = "RecyclerView").role())
        assertEquals("CustomView", node(0, className = "CustomView").role())
    }

    @Test
    fun `状态串包含可点击滚动选中与不可用`() {
        val n = node(0, clickable = true, scrollable = true, checkable = true, checked = true, enabled = false)
        val s = n.states()
        assertTrue(s, s.contains("点击"))
        assertTrue(s, s.contains("滚动"))
        assertTrue(s, s.contains("已选"))
        assertTrue(s, s.contains("不可用"))
    }

    @Test
    fun `标签优先级为正文 内容描述 输入提示`() {
        assertEquals("正文", node(0, text = "正文", desc = "描述", hint = "提示").label())
        assertEquals("描述", node(0, desc = "描述", hint = "提示").label())
        assertEquals("提示", node(0, hint = "提示").label())
    }

    @Test
    fun `渲染包含应用页面屏幕尺寸与元素计数`() {
        val out = snapshot(listOf(node(0, text = "登录", clickable = true))).render()
        assertTrue(out, out.contains("示例应用"))
        assertTrue(out, out.contains("com.example.app"))
        assertTrue(out, out.contains("MainActivity"))
        assertTrue(out, out.contains("1080x2400"))
        assertTrue(out, out.contains("元素 1 个"))
        assertTrue(out, out.contains("0. [按钮] 登录") || out.contains("0. [文本] 登录"))
    }

    @Test
    fun `元素过多时分页且序号保持全局编号`() {
        val nodes = (0 until 600).map { node(it, text = "列表项 $it " + "内容".repeat(10)) }
        val first = snapshot(nodes).render()
        assertTrue(first, first.contains("继续读下一页用 screen_read offset="))
        val offset = Regex("offset=(\\d+)").find(first)!!.groupValues[1].toInt()
        assertTrue("offset 应大于 0", offset > 0)
        val second = snapshot(nodes).render(offset)
        assertTrue(second, second.contains("$offset. ["))
        assertTrue(second, !second.contains("\n0. ["))
    }

    @Test
    fun `offset 越界时给出明确提示而不是空白`() {
        val out = snapshot(listOf(node(0, text = "a"))).render(99)
        assertTrue(out, out.contains("已超过元素总数"))
    }

    @Test
    fun `超长节点文本标注真实总字数`() {
        val long = "字".repeat(5_000)
        val out = snapshot(listOf(node(0, text = long, labelTotal = 5_000))).render()
        assertTrue(out, out.contains("共 5000 字"))
        assertTrue(out, out.contains("前 $SCREEN_NODE_TEXT_CHARS 字"))
        assertTrue(out, out.contains("字".repeat(SCREEN_NODE_TEXT_CHARS)))
    }

    @Test
    fun `空界面按原因给出不同诊断而不是笼统一句`() {
        val noWindow = snapshot(emptyList()).copy(
            windowCount = 0,
            emptyReason = EmptyReason.NO_WINDOW,
        )
        val noWindowOut = noWindow.render()
        assertTrue(noWindowOut, noWindowOut.contains("没有返回任何窗口"))
        assertTrue(noWindowOut, noWindowOut.contains("关掉再重新开启"))

        val emptyTree = snapshot(emptyList()).copy(
            windowCount = 1,
            emptyReason = EmptyReason.EMPTY_TREE,
        )
        val emptyTreeOut = emptyTree.render()
        assertTrue(emptyTreeOut, emptyTreeOut.contains("没有可遍历节点"))
        assertTrue(emptyTreeOut, emptyTreeOut.contains("screenshot"))

        val filtered = snapshot(emptyList()).copy(
            windowCount = 1,
            emptyReason = EmptyReason.ALL_FILTERED,
            walkedNodes = 137,
        )
        val filteredOut = filtered.render()
        assertTrue(filteredOut, filteredOut.contains("遍历到 137 个节点但全部被过滤"))

        val self = snapshot(emptyList()).copy(isSelfUi = true, windowCount = 1)
        assertTrue(self.render(), self.render().contains("星梦(Ximora)自己的窗口"))
    }

    @Test
    fun `层级缩进让嵌套结构可读`() {
        val out = snapshot(
            listOf(
                node(0, text = "容器", scrollable = true, depth = 0),
                node(1, text = "子项", clickable = true, depth = 2),
            ),
        ).render()
        val lines = out.lines()
        val parent = lines.first { it.startsWith("0. ") }
        val child = lines.first { it.contains("1. [") }
        assertTrue("子节点应比父节点缩进更深", child.indexOf("1.") > parent.indexOf("0."))
    }


    @Test
    fun `方向滑动与手指移动方向一致`() {
        val w = 1000
        val h = 2000
        val up = SwipeGeometry.forDirection("up", w, h)!!
        assertEquals("up 手指上划：y 从大到小", true, up.to.y < up.from.y)
        val down = SwipeGeometry.forDirection("down", w, h)!!
        assertEquals("down 手指下划：y 从小到大", true, down.to.y > down.from.y)
        val left = SwipeGeometry.forDirection("left", w, h)!!
        assertTrue("left 手指左划：x 从大到小", left.to.x < left.from.x)
        val right = SwipeGeometry.forDirection("right", w, h)!!
        assertTrue("right 手指右划：x 从小到大", right.to.x > right.from.x)
    }

    @Test
    fun `方向滑动避开屏幕边缘手势区`() {
        val h = 2000
        val up = SwipeGeometry.forDirection("up", 1000, h)!!
        assertTrue(up.from.y in (h * 28 / 100)..(h * 72 / 100))
        assertTrue(up.to.y in (h * 28 / 100)..(h * 72 / 100))
    }

    @Test
    fun `非法方向与无效尺寸返回 null`() {
        assertNull(SwipeGeometry.forDirection("diagonal", 1000, 2000))
        assertNull(SwipeGeometry.forDirection("up", 0, 2000))
        assertNull(SwipeGeometry.forDirection("up", 1000, 0))
    }

    @Test
    fun `自定义滑动会 clamp 到屏幕内并拒绝零位移`() {
        val s = SwipeGeometry.custom(-50, -50, 5000, 5000, 1000, 2000)!!
        assertEquals(0, s.from.x)
        assertEquals(0, s.from.y)
        assertEquals(999, s.to.x)
        assertEquals(1999, s.to.y)
        assertNull("起止相同的手势没有意义", SwipeGeometry.custom(10, 10, 10, 10, 1000, 2000))
    }

    @Test
    fun `自定义滑动时长被限制在合理区间`() {
        val tooFast = SwipeGeometry.custom(0, 0, 100, 100, 1000, 2000, durationMs = 1)!!
        assertEquals(50L, tooFast.durationMs)
        val tooSlow = SwipeGeometry.custom(0, 0, 100, 100, 1000, 2000, durationMs = 99_999)!!
        assertEquals(3_000L, tooSlow.durationMs)
    }

    @Test
    fun `可滚动区域计数提示模型可以翻页`() {
        val snap = snapshot(
            listOf(node(0, scrollable = true), node(1, scrollable = true), node(2, text = "按钮")),
        )
        assertEquals(2, snap.scrollableCount)
        assertNotNull(snap.render())
    }
}
