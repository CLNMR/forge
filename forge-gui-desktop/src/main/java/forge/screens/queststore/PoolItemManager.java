package forge.screens.queststore;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import forge.item.InventoryItem;
import forge.itemmanager.IItemManager;
import forge.itemmanager.ItemManagerConfig;
import forge.util.ItemPool;

/**
 * A headless item manager backed by an {@link ItemPool}: lets the store screen reuse the quest
 * spell shop's buying code, which talks to item managers, without showing any tables.
 */
final class PoolItemManager implements IItemManager<InventoryItem> {
    private ItemPool<InventoryItem> pool = new ItemPool<>(InventoryItem.class);
    private String caption = "";

    @Override public ItemManagerConfig getConfig() { return null; }
    @Override public void setup(final ItemManagerConfig config0) { }
    @Override public Class<InventoryItem> getGenericType() { return InventoryItem.class; }
    @Override public String getCaption() { return caption; }
    @Override public void setCaption(final String c) { caption = c; }
    @Override public ItemPool<InventoryItem> getPool() { return pool; }
    @Override
    public void setPool(final Iterable<InventoryItem> items) {
        pool = new ItemPool<>(InventoryItem.class);
        pool.addAllFlat(items);
    }
    @Override
    public void setPool(final ItemPool<InventoryItem> poolView, final boolean infinite) {
        pool = new ItemPool<>(InventoryItem.class);
        pool.addAll(poolView);
    }
    @Override public void setPool(final ItemPool<InventoryItem> pool0) { setPool(pool0, false); }
    @Override public int getItemCount() { return pool.countAll(); }
    @Override public int getSelectionCount() { return 0; }
    @Override public InventoryItem getSelectedItem() { return null; }
    @Override public Collection<InventoryItem> getSelectedItems() { return new ArrayList<>(); }
    @Override public ItemPool<InventoryItem> getSelectedItemPool() { return new ItemPool<>(InventoryItem.class); }
    @Override public boolean setSelectedItem(final InventoryItem item) { return false; }
    @Override public boolean setSelectedItems(final Iterable<InventoryItem> items) { return false; }
    @Override public InventoryItem stringToItem(final String str) { return null; }
    @Override public boolean setSelectedString(final String str) { return false; }
    @Override public boolean setSelectedStrings(final Iterable<String> strings) { return false; }
    @Override public boolean selectItemEntrys(final Iterable<Entry<InventoryItem, Integer>> itemEntrys) { return false; }
    @Override public void selectAll() { }
    @Override public int getSelectedIndex() { return -1; }
    @Override public Iterable<Integer> getSelectedIndices() { return List.of(); }
    @Override public void setSelectedIndex(final int index) { }
    @Override public void setSelectedIndices(final Integer[] indices) { }
    @Override public void setSelectedIndices(final Iterable<Integer> indices) { }
    @Override public void addItem(final InventoryItem item, final int qty) { pool.add(item, qty); }
    @Override public void addItems(final Iterable<Entry<InventoryItem, Integer>> itemsToAdd) { pool.addAll(itemsToAdd); }
    @Override public void removeItem(final InventoryItem item, final int qty) { pool.remove(item, qty); }
    @Override public void removeItems(final Iterable<Map.Entry<InventoryItem, Integer>> itemsToRemove) { pool.removeAll(itemsToRemove); }
    @Override public void removeAllItems() { pool.clear(); }
    @Override public void scrollSelectionIntoView() { }
    @Override public int getItemCount(final InventoryItem item) { return pool.count(item); }
    @Override public ItemPool<InventoryItem> getFilteredItems() { return pool; }
    @Override public boolean applyFilters() { return false; }
}
