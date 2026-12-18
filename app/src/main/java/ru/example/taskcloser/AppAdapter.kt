package ru.example.taskcloser

import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
    private val items: List<AppItem>,
    private val onOpen: (AppItem) -> Unit,
    private val onClose: (Int) -> Unit
) : RecyclerView.Adapter<AppAdapter.VH>() {

    class VH(view: android.view.View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.icon)
        val name: TextView = view.findViewById(R.id.name)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
        return VH(v)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.icon.setImageDrawable(item.icon)
        holder.name.text = item.label

        holder.itemView.setOnClickListener { onOpen(item) }

        // Стрелка ВВЕРХ на пульте закрывает приложение (как свайп вверх в Android)
        holder.itemView.setOnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN &&
                (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DEL)
            ) {
                val pos = holder.bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onClose(pos)
                true
            } else false
        }
    }
}
