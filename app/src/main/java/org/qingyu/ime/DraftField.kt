package org.qingyu.ime

import android.annotation.SuppressLint
import android.text.Editable
import android.text.InputFilter
import android.view.inputmethod.BaseInputConnection
import android.widget.EditText

/** Local editor in the IME window. Never request a second keyboard or edit the host. */
@SuppressLint("ViewConstructor")
class DraftField(ime:Keyboard,value:String):EditText(ime) {
    val connection=object:BaseInputConnection(this,true){
        override fun getEditable():Editable=text
    }
    init {
        showSoftInputOnFocus=false
        // Keep pasted line breaks in the saved phrase while editing in one row.
        maxLines=1
        setHorizontallyScrolling(true)
        transformationMethod=android.text.method.SingleLineTransformationMethod.getInstance()
        isSaveEnabled=false
        importantForAutofill=IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        importantForContentCapture=IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        filters=arrayOf(InputFilter.LengthFilter(12000))
        setText(value)
        setSelection(length())
    }
    fun erase(){
        val end=maxOf(selectionStart,selectionEnd)
        var start=minOf(selectionStart,selectionEnd)
        if(start<0 || end==0)return
        if(start==end){
            val it=android.icu.text.BreakIterator.getCharacterInstance()
            it.setText(text.toString())
            start=it.preceding(end).coerceAtLeast(0)
        }
        text.delete(start,end)
        setSelection(start)
    }
}
