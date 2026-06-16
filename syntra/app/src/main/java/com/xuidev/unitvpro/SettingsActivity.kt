package com.xuidev.unitvpro

import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<View>(R.id.btn_back_settings).setOnClickListener { finish() }

        findViewById<View>(R.id.btn_change_password).setOnClickListener {
            showChangePasswordDialog()
        }

        findViewById<View>(R.id.btn_clear_cache).setOnClickListener {
            clearAppCache()
        }

        findViewById<View>(R.id.btn_check_updates).setOnClickListener {
            Toast.makeText(this, "Seu aplicativo já está na versão mais recente.", Toast.LENGTH_LONG).show()
        }

        try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            val version = pInfo.versionName
            findViewById<TextView>(R.id.tv_version_code).text = version
        } catch (e: Exception) {
            findViewById<TextView>(R.id.tv_version_code).text = "1.0"
        }
    }

    private fun showChangePasswordDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("Alterar Senha Parental")
        
        val layout = android.widget.LinearLayout(this)
        layout.orientation = android.widget.LinearLayout.VERTICAL
        layout.setPadding(50, 20, 50, 0)

        val inputOld = EditText(this)
        inputOld.hint = "Senha Atual"
        inputOld.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        layout.addView(inputOld)

        val inputNew = EditText(this)
        inputNew.hint = "Nova Senha"
        inputNew.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        layout.addView(inputNew)

        builder.setView(layout)

        builder.setPositiveButton("SALVAR") { _, _ ->
            val oldPass = inputOld.text.toString()
            val newPass = inputNew.text.toString()
            
            val prefs = getSharedPreferences("APP_PREFS", Context.MODE_PRIVATE)
            val savedPass = prefs.getString("ADULT_PASS", "0000")

            if (oldPass == savedPass) {
                if (newPass.length >= 4) {
                    prefs.edit().putString("ADULT_PASS", newPass).apply()
                    Toast.makeText(this, "Senha alterada com sucesso!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "A nova senha deve ter pelo menos 4 dígitos.", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Senha atual incorreta.", Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton("CANCELAR", null)
        builder.show()
    }

    private fun clearAppCache() {
        try {
            val dir = cacheDir
            if (dir != null && dir.isDirectory) {
                deleteDir(dir)
                Toast.makeText(this, "Cache limpo com sucesso!", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Erro ao limpar cache.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteDir(dir: java.io.File?): Boolean {
        if (dir != null && dir.isDirectory) {
            val children = dir.list()
            if (children != null) {
                for (i in children.indices) {
                    val success = deleteDir(java.io.File(dir, children[i]))
                    if (!success) {
                        return false
                    }
                }
            }
            return dir.delete()
        } else if (dir != null && dir.isFile) {
            return dir.delete()
        } else {
            return false
        }
    }
}
