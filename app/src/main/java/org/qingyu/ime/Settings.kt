package org.qingyu.ime

import android.app.*
import android.os.*
import android.content.*
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.widget.*
import android.net.Uri

class Settings:Activity(){
    private lateinit var page:LinearLayout
    private var status="普通输入与听写均在本机运行"
    private var busy=false
    private val green=Color.rgb(12,119,107)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        page=LinearLayout(this).apply{orientation=1;setPadding(dp(20),dp(18),dp(20),dp(32))}
        val scroll=ScrollView(this).apply{
            setBackgroundColor(0xfff2f7f5.toInt());addView(page)
            setOnApplyWindowInsetsListener{v,i->
                @Suppress("DEPRECATION")
                v.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom)
                i
            }
        }
        setContentView(scroll)
        draw()
    }
    private fun label(s:String,sz:Int=15,bold:Boolean=false){
        page.addView(TextView(this).apply{
            text=s;textSize=sz.toFloat();setTextColor(if(bold)green else 0xff38534f.toInt())
            if(bold)setTypeface(typeface,Typeface.BOLD)
            setPadding(dp(4),dp(if(bold)18 else 8),dp(4),dp(7))
        })
    }
    private fun action(s:String,primary:Boolean=false,go:()->Unit){
        page.addView(Button(this).apply{
            isAllCaps=false;text=s;isEnabled=!busy;textSize=15f
            setTextColor(if(primary)Color.WHITE else green)
            background=GradientDrawable().apply{cornerRadius=dp(14).toFloat();setColor(if(primary)green else Color.WHITE)}
            setOnClickListener{go()}
        },LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(7)})
    }
    private fun job(work:(Context)->String){
        if(busy)return
        val app=applicationContext
        busy=true;status="正在校验与部署，请稍候…";draw()
        worker.execute {
            val result=runCatching{work(app)}.getOrElse{"操作失败，请检查原始文件、可用空间和设备架构"}
            mainThread.post {if(!isDestroyed){busy=false;status=result;draw()}}
        }
    }
    @Deprecated("Local document picker")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        if(requestCode==42 && resultCode==RESULT_OK){
            val items=data?.clipData
            val uris=if(items!=null)(0 until items.itemCount).mapNotNull{items.getItemAt(it).uri} else listOfNotNull(data?.data)
            job { c->uris.take(4).joinToString("\n"){install(c,it)} }
        }
    }
    private fun draw(){
        page.removeAllViews()
        label("青屿输入法",28,true);label(status)
        action("在系统中启用青屿",true){startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))}
        action("切换输入法"){getSystemService(InputMethodManager::class.java).showInputMethodPicker()}
        val test=EditText(this).apply{hint="在这里试打字";setTextColor(Color.BLACK);minHeight=dp(60);isSaveEnabled=false}
        page.addView(test)
        label("离线资源",20,true)
        label("雾凇用于中文全拼。听写需导入语音检测和对应语言模型。点下方资源会打开外部浏览器联网下载，也可直接导入青屿语音整包 ZIP。所有资源都无需解压。")
        action(if(busy)"处理中…" else "导入文件（支持多选）",true){
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
                type="*/*";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
            },42)
        }
        packs.forEachIndexed{i,p->
            val ok=if(i==0) ready() else java.io.File(base,p.file).length()==p.expanded
            val name=listOf("雾凇拼音 · 17 MB","中文语音 · 37 MB","英文语音 · 33 MB","语音检测 · 2 MB")[i]
            action((if(ok)"已就绪    " else "下载    ")+name){
                runCatching{startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(p.link)).addCategory(Intent.CATEGORY_BROWSABLE))}
                    .onFailure{status="未找到浏览器，请按说明手动下载";draw()}
            }
        }
        action("授权麦克风（仅用于主动听写）"){requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO),1)}
        label("显示与隐私",20,true)
        label("上滑预览符号，继续上滑直接输入。双击 ⇧ 锁定大写。拼音未选词时切换到英文会保留原字母。")
        label("回车左侧或文字编辑右下角可打开剪贴板与常用语。开启自动记录时，青屿服务运行期间会读取系统复制的文字，即使键盘收起也可能记录。历史只在内存中保留 20 条，跳过隐私输入和标为敏感的内容。置顶和常用语以明文保存在应用私有目录，请勿保存敏感信息。")
        val auto=prefs.getBoolean("autoClips",true)
        action("自动记录剪贴板 · "+if(auto)"开" else "关"){
            prefs.edit().putBoolean("autoClips",!auto).putLong("clipSince",System.currentTimeMillis()).apply()
            draw()
        }
        val style=prefs.getInt("theme",0)
        action("键盘主题 · "+listOf("跟随系统","浅色","深色")[style]){
            prefs.edit().putInt("theme",(style+1)%3).apply();draw()
        }
        action("清除个人词库、置顶和常用语"){
            confirm("同时清除青屿的临时剪贴记录，保留系统剪贴板与已导入的资源。"){
                prefs.edit().remove("book").putLong("wipe",System.currentTimeMillis()).apply()
                job{c->Engine.shutdown();check(java.io.File(c.base,"user").deleteRecursively())
                    if(java.io.File(c.base,"ice").isDirectory){check(Engine.begin(c,true));Engine.end()}
                    "个人数据已清除"}
            }
        }
        action("移除语音模型"){confirm("下次听写前需要重新导入模型。"){
            job{c->packs.drop(1).forEach{val f=java.io.File(c.base,it.file);check(!f.exists()||f.delete())};"已移除模型"}
        }}
        label("青屿 0.1.3 · 个人测试版",15,true)
        action("第三方声明与许可"){
            val files=assets.list("notices")?:return@action
            AlertDialog.Builder(this).setItems(files){_,i->
                val view=TextView(this).apply{text=assets.open("notices/"+files[i]).bufferedReader().use{it.readText()};setPadding(20,20,20,20)}
                AlertDialog.Builder(this).setView(ScrollView(this).apply{addView(view)}).setPositiveButton("关闭",null).show()
            }.show()
        }
    }
    private fun confirm(message:String,yes:()->Unit){
        AlertDialog.Builder(this).setMessage(message).setPositiveButton("确认"){_,_->yes()}.setNegativeButton("取消",null).show()
    }
}
