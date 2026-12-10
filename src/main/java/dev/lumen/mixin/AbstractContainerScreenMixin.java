package dev.lumen.mixin;

import dev.lumen.module.ModuleManager;
import dev.lumen.module.util.MouseTweaksModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashSet;
import java.util.Set;

/** Mouse Tweaks: Shift + протяжка и колесо. Только обычные клики — как у самого мода. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	@Shadow @Final protected AbstractContainerMenu menu;
	@Shadow protected @Nullable Slot hoveredSlot;

	@Shadow protected abstract void slotClicked(Slot slot, int slotId, int button, ClickType type);

	@Shadow protected abstract @Nullable Slot getHoveredSlot(double x, double y);

	/** Слоты, уже перекинутые за текущую протяжку. */
	@Unique private final Set<Slot> lumen$dragged = new HashSet<>();

	@Unique
	private boolean lumen$active() {
		if ((Object) this instanceof CreativeModeInventoryScreen) return false; // у креатива свои клики
		return ModuleManager.get(MouseTweaksModule.class).isEnabled();
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"))
	private void lumen$clickStart(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		lumen$dragged.clear();
		// первый слот перекидывает сама ванилла (обычный Shift-клик) — второй раз его не трогаем
		Slot slot = getHoveredSlot(event.x(), event.y());
		if (slot != null) lumen$dragged.add(slot);
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void lumen$shiftDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (!lumen$active() || !ModuleManager.get(MouseTweaksModule.class).shiftDrag.isOn()) return;
		if (event.button() != 0 || !(event.hasShiftDown() || Minecraft.getInstance().hasShiftDown()) || !menu.getCarried().isEmpty()) return;
		Slot slot = getHoveredSlot(event.x(), event.y());
		if (slot != null && slot.hasItem() && lumen$dragged.add(slot)) {
			slotClicked(slot, slot.index, 0, ClickType.QUICK_MOVE);
		}
		cir.setReturnValue(true);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void lumen$wheel(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
		if (!lumen$active() || scrollY == 0) return;
		MouseTweaksModule m = ModuleManager.get(MouseTweaksModule.class);
		if (!m.wheel.isOn()) return;
		Slot slot = hoveredSlot;
		if (slot == null || !slot.hasItem() || !menu.getCarried().isEmpty()) return;
		ItemStack stack = slot.getItem();
		if (stack.has(DataComponents.BUNDLE_CONTENTS)) return; // мешочек листается ванильно
		boolean push = (scrollY < 0) != m.invertWheel.isOn(); // вниз — отдать в другой инвентарь
		if (push) lumen$push(slot, stack);
		else lumen$pull(slot, stack);
		cir.setReturnValue(true);
	}

	/** Один предмет из slot — в другую часть (сундук ↔ инвентарь, или хотбар ↔ рюкзак). */
	@Unique
	private void lumen$push(Slot from, ItemStack stack) {
		if (!from.mayPickup(Minecraft.getInstance().player)) return;
		Slot target = null;
		for (Slot s : menu.slots) { // сначала стопка того же предмета, где есть место
			if (lumen$other(from, s) && s.hasItem() && ItemStack.isSameItemSameComponents(s.getItem(), stack)
					&& s.getItem().getCount() < s.getMaxStackSize(s.getItem())) {
				target = s;
				break;
			}
		}
		if (target == null) {
			for (Slot s : menu.slots) {
				if (lumen$other(from, s) && !s.hasItem() && s.mayPlace(stack)) {
					target = s;
					break;
				}
			}
		}
		if (target == null) return;
		slotClicked(from, from.index, 0, ClickType.PICKUP);     // взять стопку
		slotClicked(target, target.index, 1, ClickType.PICKUP); // положить один
		slotClicked(from, from.index, 0, ClickType.PICKUP);     // вернуть остальное
	}

	/** Один такой же предмет из другой части — в slot. */
	@Unique
	private void lumen$pull(Slot into, ItemStack stack) {
		if (stack.getCount() >= into.getMaxStackSize(stack)) return;
		for (Slot s : menu.slots) {
			if (lumen$other(into, s) && s.hasItem() && ItemStack.isSameItemSameComponents(s.getItem(), stack)
					&& s.mayPickup(Minecraft.getInstance().player)) {
				slotClicked(s, s.index, 0, ClickType.PICKUP);
				slotClicked(into, into.index, 1, ClickType.PICKUP);
				slotClicked(s, s.index, 0, ClickType.PICKUP);
				return;
			}
		}
	}

	/** b — в «другой» части относительно a. Результат крафта и броня не участвуют. */
	@Unique
	private boolean lumen$other(Slot a, Slot b) {
		if (a == b || b instanceof ResultSlot) return false;
		boolean aInv = a.container instanceof Inventory, bInv = b.container instanceof Inventory;
		if (menu instanceof InventoryMenu || lumen$onlyPlayerSlots()) {
			// свой инвентарь: хотбар (0..8) ↔ рюкзак (9..35); броня/вторая рука/крафт не трогаем
			if (!aInv || !bInv) return false;
			int ai = a.getContainerSlot(), bi = b.getContainerSlot();
			if (ai > 35 || bi > 35) return false;
			return (ai < 9) != (bi < 9);
		}
		return aInv != bInv;
	}

	@Unique
	private boolean lumen$onlyPlayerSlots() {
		for (Slot s : menu.slots) if (!(s.container instanceof Inventory) && !(s instanceof ResultSlot)) return false;
		return true;
	}
}
