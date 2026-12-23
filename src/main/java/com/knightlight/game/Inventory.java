package com.knightlight.game;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Inventory implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private List<Equipment> equipment;
    
    public Inventory() { this.equipment = new ArrayList<>(); }
    
    public void addEquipment(Equipment item) { if (item != null) equipment.add(item); }
    
    public List<Equipment> getEquipment() { return equipment; }
}
