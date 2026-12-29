package com.firetv.proxytoggle

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.min

/**
 * Compact two-column Fire TV interface. D-Pad focus is visible; no network
 * access, background services, stored passwords or preconfigured endpoints.
 */
class MainActivity : Activity() {
    private lateinit var store: ProxyStore
    private lateinit var proxy: ProxySettings
    private lateinit var profiles: MutableList<ProxyProfile>
    private var selectedIndex = 0

    private lateinit var statusBadge: TextView
    private lateinit var profileCount: TextView
    private lateinit var profileName: TextView
    private lateinit var profileEndpoint: TextView
    private lateinit var currentEndpoint: TextView
    private lateinit var feedback: TextView
    private lateinit var toggleButton: Button
    private lateinit var previousButton: Button
    private lateinit var nextButton: Button
    private lateinit var addButton: Button
    private lateinit var editButton: Button
    private lateinit var deleteButton: Button
    private lateinit var resetButton: Button
    private var verifying = false

    private val handler = Handler(Looper.getMainLooper())
    private val closeAfterToggle = Runnable { finish() }

    private val ink = Color.rgb(236, 242, 252)
    private val muted = Color.rgb(149, 167, 190)
    private val soft = Color.rgb(189, 205, 224)
    private val blue = Color.rgb(24, 112, 204)
    private val blueFocused = Color.rgb(34, 138, 238)
    private val slate = Color.rgb(34, 46, 65)
    private val accent = Color.rgb(92, 181, 249)
    private val green = Color.rgb(94, 218, 160)
    private val amber = Color.rgb(250, 197, 113)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ProxyStore(this)
        proxy = ProxySettings(this)
        profiles = store.profiles()
        selectedIndex = store.selectedIndex(profiles.size)
        drawScreen()
        refresh()
        (if (profiles.isEmpty()) addButton else toggleButton).requestFocus()
    }

    override fun onResume() {
        super.onResume()
        if (::statusBadge.isInitialized) refresh()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun shape(fill: Int, radius: Int = 16, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(2), stroke)
        }

    private fun buttonBackground(normal: Int, focused: Int): StateListDrawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), shape(focused, 12, accent))
            addState(intArrayOf(android.R.attr.state_focused), shape(focused, 12, accent))
            addState(intArrayOf(), shape(normal, 12))
        }

    private fun text(
        value: String,
        size: Float,
        color: Int = ink,
        bold: Boolean = false,
        gravityValue: Int = Gravity.START
    ): TextView = TextView(this).apply {
        this.text = value
        textSize = size
        setTextColor(color)
        gravity = gravityValue
        if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        includeFontPadding = true
    }

    private fun action(
        label: String,
        primary: Boolean = false,
        onPress: () -> Unit
    ): Button = Button(this).apply {
        id = View.generateViewId()
        text = label
        textSize = if (primary) 20f else 16f
        setAllCaps(false)
        setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(Color.WHITE)
        minHeight = dp(if (primary) 64 else 51)
        minimumHeight = dp(if (primary) 64 else 51)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = buttonBackground(if (primary) blue else slate, if (primary) blueFocused else Color.rgb(54, 83, 120))
        stateListAnimator = null
        isFocusable = true
        setOnClickListener { onPress() }
        setOnFocusChangeListener { view, focused ->
            view.animate().scaleX(if (focused) 1.018f else 1f)
                .scaleY(if (focused) 1.018f else 1f).setDuration(100).start()
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(Color.rgb(22, 33, 49), 20, Color.rgb(43, 61, 83))
        setPadding(dp(22), dp(18), dp(22), dp(18))
    }

    private fun put(
        parent: LinearLayout,
        view: View,
        top: Int = 0,
        bottom: Int = 0
    ) {
        parent.addView(view, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        })
    }

    private fun putInRow(parent: LinearLayout, view: View, weight: Float, right: Int = 0) {
        parent.addView(view, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, weight
        ).apply { rightMargin = dp(right) })
    }

    private fun truncate(view: TextView) {
        view.maxLines = 1
        view.ellipsize = TextUtils.TruncateAt.END
    }

    private fun drawScreen() {
        val screen = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(11, 18, 30))
            clipToPadding = false
        }
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(20), dp(28), dp(12))
        }
        screen.addView(wrapper)
        val width = min(resources.displayMetrics.widthPixels - dp(56), dp(1120))
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrapper.addView(content, LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT))

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
        }
        val mark = text("P", 25f, Color.WHITE, true, Gravity.CENTER).apply {
            background = shape(blue, 13)
        }
        header.addView(mark, LinearLayout.LayoutParams(dp(49), dp(49)).apply {
            rightMargin = dp(16)
        })
        val titleColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        put(titleColumn, text("Proxy Toggle", 26f, ink, true))
        put(titleColumn, text("Controle de proxy para Fire TV", 14f, muted), top = 1)
        header.addView(titleColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        statusBadge = text("", 15f, green, true, Gravity.CENTER).apply {
            background = shape(Color.rgb(21, 55, 54), 30)
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        header.addView(statusBadge)
        put(content, header, bottom = 20)

        val wide = resources.configuration.screenWidthDp >= 720
        val panels = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.TOP
        }

        val left = card()
        val right = card()
        if (wide) {
            putInRow(panels, left, 1.17f, right = 16)
            putInRow(panels, right, 0.83f)
        } else {
            put(panels, left, bottom = 14)
            put(panels, right)
        }
        put(content, panels)

        put(left, text("PERFIL SELECIONADO", 12f, muted, true), bottom = 9)
        profileName = text("", 29f, ink, true).also { truncate(it) }
        put(left, profileName)
        profileEndpoint = text("", 18f, soft).also { truncate(it) }
        put(left, profileEndpoint, top = 5)
        profileCount = text("", 13f, muted)
        put(left, profileCount, top = 12)

        val divider = View(this).apply { setBackgroundColor(Color.rgb(48, 65, 86)) }
        left.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
            topMargin = dp(19)
            bottomMargin = dp(16)
        })

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        previousButton = action("◀", onPress = { stepProfile(-1) })
        nextButton = action("▶", onPress = { stepProfile(1) })
        nav.addView(previousButton, LinearLayout.LayoutParams(dp(73), dp(53)))
        val between = text("Alternar perfil", 15f, muted, false, Gravity.CENTER)
        nav.addView(between, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(nextButton, LinearLayout.LayoutParams(dp(73), dp(53)))
        put(left, nav)

        toggleButton = action("Ativar proxy", primary = true) { applySelected() }
        put(left, toggleButton, top = 14)
        feedback = text("", 13f, muted)
        feedback.minHeight = dp(37)
        put(left, feedback, top = 12)

        put(right, text("GERENCIAR PERFIS", 12f, muted, true), bottom = 10)
        addButton = action("+  Novo perfil") { editProfile(null) }
        editButton = action("Editar perfil selecionado") { editProfile(selectedIndex) }
        deleteButton = action("Excluir perfil") { deleteSelected() }
        put(right, addButton)
        put(right, editButton, top = 7)
        put(right, deleteButton, top = 7)

        val miniDivider = View(this).apply { setBackgroundColor(Color.rgb(48, 65, 86)) }
        right.addView(miniDivider, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)
        ).apply { topMargin = dp(14); bottomMargin = dp(13) })

        put(right, text("CONFIGURAÇÃO DO FIRE OS", 12f, muted, true), bottom = 5)
        currentEndpoint = text("", 16f, soft).apply { maxLines = 3 }
        put(right, currentEndpoint)

        resetButton = action("Desativar proxy global") { confirmReset() }
        put(right, resetButton, top = 12)

        val helpButton = action("Sobre usuário e senha") { showAuthenticationInfo() }
        put(right, helpButton, top = 11)

        val footer = text("D-Pad: navegar   •   OK: selecionar   •   Voltar: sair", 13f, muted, false, Gravity.CENTER)
        put(content, footer, top = 15)

        toggleButton.nextFocusRightId = addButton.id
        addButton.nextFocusLeftId = toggleButton.id
        editButton.nextFocusLeftId = toggleButton.id
        deleteButton.nextFocusLeftId = toggleButton.id
        previousButton.nextFocusDownId = toggleButton.id
        nextButton.nextFocusDownId = toggleButton.id

        setContentView(screen)
    }

    private fun selected(): ProxyProfile? = profiles.getOrNull(selectedIndex)

    private fun refresh() {
        val chosen = selected()
        val state = try {
            proxy.readSnapshot()
        } catch (error: Exception) {
            statusBadge.text = "●  Estado desconhecido"
            statusBadge.setTextColor(amber)
            profileName.text = chosen?.name ?: "Nenhum perfil"
            profileEndpoint.text = chosen?.endpoint ?: "Adicione um servidor para comecar."
            profileCount.text = if (chosen == null) "Nenhum perfil salvo" else
                "PERFIL ${selectedIndex + 1} DE ${profiles.size}"
            currentEndpoint.text = "Falha ao ler o estado do sistema: " +
                (error.message ?: "erro desconhecido")
            toggleButton.isEnabled = false
            resetButton.isEnabled = false
            previousButton.isEnabled = !verifying && profiles.size > 1
            nextButton.isEnabled = !verifying && profiles.size > 1
            editButton.isEnabled = !verifying && chosen != null
            deleteButton.isEnabled = !verifying && chosen != null
            addButton.isEnabled = !verifying && profiles.size < store.maxProfiles
            return
        }

        val definitelyOff = state.fullyDisabled
        val networkStillActive = state.networkOrCachedProxy
        statusBadge.text = when {
            definitelyOff -> "●  Desativado"
            networkStillActive -> "●  Proxy ainda ativo"
            state.globalConfigured -> "●  Ativo"
            else -> "●  Nao verificado"
        }
        statusBadge.setTextColor(if (definitelyOff) green else amber)
        statusBadge.background = shape(
            if (definitelyOff) Color.rgb(21, 55, 54) else Color.rgb(65, 48, 29), 30
        )

        profileName.text = chosen?.name ?: "Nenhum perfil"
        profileEndpoint.text = chosen?.endpoint ?: "Adicione um servidor para comecar."
        profileCount.text = if (chosen == null) "Nenhum perfil salvo" else
            "PERFIL ${selectedIndex + 1} DE ${profiles.size}"

        currentEndpoint.text = when {
            state.globalConfigured ->
                "Global: ${state.globalAddress}\nSistema: ${state.effectiveProxy ?: "Nao confirmado"}"
            networkStillActive -> "Global: limpo\nRede/sistema: ${state.effectiveProxy}"
            definitelyOff -> "Global: limpo\nSistema: sem proxy detectado"
            else -> "Configuracao global limpa; leitura do servico indisponivel"
        }

        toggleButton.text = when {
            chosen == null -> "Crie um perfil para comecar"
            state.activeEndpoint == chosen.endpoint -> "Desativar proxy"
            else -> "Ativar perfil"
        }
        toggleButton.background = buttonBackground(
            if (chosen != null && state.activeEndpoint == chosen.endpoint) Color.rgb(148, 56, 61)
            else blue,
            if (chosen != null && state.activeEndpoint == chosen.endpoint) Color.rgb(186, 65, 71)
            else blueFocused
        )

        toggleButton.isEnabled = !verifying && chosen != null
        resetButton.isEnabled = !verifying && !definitelyOff
        previousButton.isEnabled = !verifying && profiles.size > 1
        nextButton.isEnabled = !verifying && profiles.size > 1
        editButton.isEnabled = !verifying && chosen != null
        deleteButton.isEnabled = !verifying && chosen != null
        addButton.isEnabled = !verifying && profiles.size < store.maxProfiles
        if (feedback.text.isNullOrBlank()) {
            feedback.text = "O proxy global e o proxy da rede sao verificados separadamente."
        }
    }

    private fun notifyUser(message: String, error: Boolean = false) {
        feedback.text = message
        feedback.setTextColor(if (error) amber else soft)
    }

    private fun stepProfile(direction: Int) {
        if (profiles.size < 2) return
        handler.removeCallbacks(closeAfterToggle)
        selectedIndex = (selectedIndex + direction + profiles.size) % profiles.size
        store.save(profiles, selectedIndex)
        notifyUser("Perfil selecionado. O proxy do sistema não foi alterado.")
        refresh()
    }

    private fun applySelected() {
        handler.removeCallbacks(closeAfterToggle)
        if (verifying) return
        val chosen = selected() ?: return
        val snapshot = try {
            proxy.readSnapshot()
        } catch (error: Exception) {
            showError(error)
            return
        }
        val active = snapshot.activeEndpoint
        if (active == chosen.endpoint) {
            startChange(null)
            return
        }
        if (snapshot.globalConfigured && active != null && active != store.lastApplied()) {
            confirm(
                "Substituir proxy existente?",
                "O sistema possui um proxy diferente: $active. Aplicar ${chosen.endpoint}?",
                "Substituir"
            ) { startChange(chosen) }
        } else {
            startChange(chosen)
        }
    }

    private fun confirmReset() {
        if (verifying) return
        handler.removeCallbacks(closeAfterToggle)
        confirm(
            "Desativar proxy global?",
            "Limpar HTTP, host, porta, exclusoes e PAC. " +
                "O proxy da propria rede Wi-Fi nao pode ser apagado pelo app.",
            "Desativar"
        ) { startChange(null) }
    }

    private fun startChange(chosen: ProxyProfile?) {
        if (verifying) return
        verifying = true
        handler.removeCallbacks(closeAfterToggle)
        try {
            if (chosen == null) proxy.deactivateGlobal() else proxy.activate(chosen)
            notifyUser("Aguardando confirmacao do servico de conectividade...")
            refresh()
            handler.postDelayed({ verifyChange(chosen, 0) }, 600)
        } catch (error: SecurityException) {
            verifying = false
            refresh()
            notifyUser("Permissao WRITE_SECURE_SETTINGS necessaria via ADB.", true)
        } catch (error: Exception) {
            verifying = false
            showError(error)
        }
    }

    private fun verifyChange(chosen: ProxyProfile?, attempt: Int) {
        val state = try {
            proxy.readSnapshot()
        } catch (error: Exception) {
            verifying = false
            showError(error)
            return
        }
        val success = if (chosen == null) state.fullyDisabled
            else state.connectivityVerified && state.effectiveProxy == chosen.endpoint &&
                !state.globalAddress.orEmpty().startsWith("PAC:")
        if (!success && attempt < 2) {
            handler.postDelayed({ verifyChange(chosen, attempt + 1) }, 700)
            return
        }

        verifying = false
        if (chosen == null && !state.globalConfigured) store.markApplied(null)
        if (success) {
            if (chosen != null) store.markApplied(chosen.endpoint)
            refresh()
            notifyUser(
                if (chosen == null) "Proxy global limpo; o sistema confirma que nao ha proxy padrao."
                else "Proxy configurado e confirmado pelo servico do Fire OS."
            )
            handler.postDelayed(closeAfterToggle, 1600)
        } else {
            refresh()
            val message = when {
                chosen != null -> "O Fire OS nao confirmou o proxy selecionado. Confira o endereco exibido."
                state.networkOrCachedProxy ->
                    "As chaves globais foram limpas, mas o proxy ainda esta ativo na rede ou em cache: " +
                        state.effectiveProxy
                state.globalConfigured ->
                    "O Fire OS ainda possui configuracoes globais de proxy. Desativacao incompleta."
                else -> "Nao foi possivel confirmar a desativacao no servico de rede."
            }
            notifyUser(message, true)
        }
    }

    private fun showError(error: Exception) {
        verifying = false
        refresh()
        notifyUser("Nao foi possivel alterar: ${error.message ?: "erro desconhecido"}", true)
    }

    private fun dialogBody(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(26), dp(24), dp(26), dp(22))
            background = shape(Color.rgb(23, 35, 52), 19, Color.rgb(66, 86, 110))
            put(this, text(title, 24f, ink, true), bottom = 8)
            put(this, text(subtitle, 15f, soft), bottom = 16)
        }

    private fun showPanel(panel: LinearLayout): Dialog {
        val dialog = Dialog(this)
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            addView(panel)
        }
        dialog.setContentView(scroll)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(min(resources.displayMetrics.widthPixels - dp(72), dp(580)),
                ViewGroup.LayoutParams.WRAP_CONTENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
        dialog.window?.setLayout(min(resources.displayMetrics.widthPixels - dp(72), dp(580)),
            ViewGroup.LayoutParams.WRAP_CONTENT)
        return dialog
    }

    private fun editorField(parent: LinearLayout, title: String, hint: String, initial: String, type: Int): EditText {
        put(parent, text(title, 14f, soft, true), top = 7, bottom = 5)
        val field = EditText(this).apply {
            id = View.generateViewId()
            inputType = type
            setSingleLine(true)
            setText(initial)
            this.hint = hint
            setHintTextColor(muted)
            setTextColor(ink)
            textSize = 18f
            background = StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused),
                    shape(Color.rgb(30, 47, 70), 10, accent))
                addState(intArrayOf(), shape(Color.rgb(13, 24, 39), 10,
                    Color.rgb(52, 71, 95)))
            }
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setSelectAllOnFocus(true)
            minHeight = dp(52)
        }
        put(parent, field, bottom = 6)
        return field
    }

    private fun editProfile(index: Int?) {
        handler.removeCallbacks(closeAfterToggle)
        val old = index?.let { profiles.getOrNull(it) }
        if (index != null && old == null) return
        if (old == null && profiles.size >= store.maxProfiles) return

        val panel = dialogBody(
            if (old == null) "Novo perfil" else "Editar perfil",
            "Informe o endereço do servidor e a porta HTTP."
        )
        val nameField = editorField(panel, "Nome", "Ex.: Principal", old?.name.orEmpty(),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
        val hostField = editorField(panel, "Servidor ou IP", "Ex.: proxy.example.com", old?.host.orEmpty(),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val portField = editorField(panel, "Porta", "Ex.: 8080", old?.port?.toString().orEmpty(),
            InputType.TYPE_CLASS_NUMBER)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancel = action("Cancelar") { }
        val save = action("Salvar perfil", primary = true) { }
        putInRow(row, cancel, 1f, right = 10)
        putInRow(row, save, 1f)
        put(panel, row, top = 14)

        val dialog = showPanel(panel)
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            val validName = try { ProxyValidation.name(nameField.text.toString()) }
            catch (error: IllegalArgumentException) {
                nameField.error = error.message
                nameField.requestFocus()
                return@setOnClickListener
            }
            val validHost = try { ProxyValidation.host(hostField.text.toString()) }
            catch (error: IllegalArgumentException) {
                hostField.error = error.message
                hostField.requestFocus()
                return@setOnClickListener
            }
            val validPort = try { ProxyValidation.port(portField.text.toString()) }
            catch (error: IllegalArgumentException) {
                portField.error = error.message
                portField.requestFocus()
                return@setOnClickListener
            }
            val saved = ProxyProfile(validName, validHost, validPort)
            if (index == null) {
                profiles.add(saved)
                selectedIndex = profiles.lastIndex
            } else {
                profiles[index] = saved
                selectedIndex = index
            }
            store.save(profiles, selectedIndex)
            dialog.dismiss()
            notifyUser("Perfil salvo. Use o botão principal para aplicá-lo.")
            refresh()
            toggleButton.requestFocus()
        }
        nameField.requestFocus()
    }

    private fun confirm(title: String, detail: String, positive: String, onConfirm: () -> Unit) {
        handler.removeCallbacks(closeAfterToggle)
        val panel = dialogBody(title, detail)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancel = action("Cancelar") {}
        val ok = action(positive, primary = true) {}
        putInRow(row, cancel, 1f, right = 10)
        putInRow(row, ok, 1f)
        put(panel, row)
        val dialog = showPanel(panel)
        cancel.setOnClickListener { dialog.dismiss() }
        ok.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        cancel.requestFocus()
    }

    private fun deleteSelected() {
        val old = selected() ?: return
        confirm(
            "Excluir perfil?",
            "Excluir “${old.name}”? O proxy atual no Fire OS não será modificado.",
            "Excluir"
        ) {
            profiles.removeAt(selectedIndex)
            selectedIndex = if (profiles.isEmpty()) 0 else selectedIndex.coerceAtMost(profiles.lastIndex)
            store.save(profiles, selectedIndex)
            notifyUser("Perfil excluído. Configuração do sistema preservada.")
            refresh()
            (if (profiles.isEmpty()) addButton else toggleButton).requestFocus()
        }
    }

    private fun showAuthenticationInfo() {
        val panel = dialogBody(
            "Usuário e senha",
            "O proxy global do Android aceita servidor e porta, mas não fornece autenticação por usuário e senha. " +
                "É necessário um encaminhador autenticado ou um mecanismo VPN para suportar essa função. " +
                "Este aplicativo não coleta senhas que não poderia utilizar."
        )
        val button = action("Entendi", primary = true) {}
        put(panel, button, top = 5)
        val dialog = showPanel(panel)
        button.setOnClickListener { dialog.dismiss() }
        button.requestFocus()
    }

    override fun onDestroy() {
        handler.removeCallbacks(closeAfterToggle)
        super.onDestroy()
    }
}
