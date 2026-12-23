package com.knightlight.game;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

public class EquipmentView extends FrameLayout {
    public EquipmentView(Context context) { super(context); init(); }
    public EquipmentView(Context context, AttributeSet attrs) { super(context, attrs); init(); }
    public EquipmentView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); init(); }

    private void init() { }

    public void updateDisplay(Player player) { }
}
