package dev.lumen.module.hud;

import dev.lumen.combat.TargetTracker;
import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.hud.HudStyle;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class TargetHudModule extends Module {
	public final BoolSetting showItems = add(new BoolSetting("Броня цели", true).describe("Показывать броню цели."));
	public final BoolSetting showDistance = add(new BoolSetting("Дистанция", true).describe("Показывать расстояние до цели."));

	public TargetHudModule() {
		super("TargetHUD", "Ник, здоровье и броня цели", Category.HUD);
		about("Карточка цели: ник, голова, полоска здоровья, броня и дистанция. Появляется, когда кого-то бьёшь.");
		setEnabledSilently(true);
		HudManager.register(new Element(this));
	}

	private static final class Element extends HudElement {
		private static final float W = 150;
		private static final float H = 46;
		private static final float FACE = 30;
		private final TargetHudModule m;
		private LivingEntity last;
		private float shownHealth;
		private float trailHealth;
		private float appear;
		private float hurtFlash;
		private long lastFrame = System.nanoTime();

		Element(TargetHudModule m) {
			super("target_hud", m, (sw, sh) -> new float[]{sw / 2f + 14, sh / 2f + 14}); // справа снизу от прицела
			this.m = m;
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
			lastFrame = now;
			setSize(Math.round(W), Math.round(H));

			LivingEntity target = TargetTracker.hudTarget();
			if (target == null && editor) target = mc.player; // превью в редакторе — на себе
			appear += ((target != null ? 1f : 0f) - appear) * Math.min(1f, dt * 10f);
			if (target != null) {
				if (target != last) {
					shownHealth = target.getHealth();
					trailHealth = shownHealth;
				}
				last = target;
			}
			if (appear < 0.02f || last == null) return;
			LivingEntity t = last;
			float a = appear;

			// появление: лёгкий масштаб от центра
			g.pose().pushMatrix();
			float s = 0.85f + 0.15f * a;
			g.pose().translate(W / 2f, H / 2f);
			g.pose().scale(s, s);
			g.pose().translate(-W / 2f, -H / 2f);
			Ui.setAlpha(a);

			hurtFlash = Math.max(t.hurtTime > 0 ? t.hurtTime / 10f : 0, hurtFlash - dt * 3f);
			HudStyle.card(g, 0, 0, W, H);
			if (hurtFlash > 0.01f) Ui.outline(g, 0, 0, W, H, HudStyle.RADIUS, 1, ColorUtil.fade(Theme.NEGATIVE, hurtFlash));

			// лицо / буква
			float fx = 8, fy = 8;
			if (t instanceof AbstractClientPlayer p) {
				int tint = ColorUtil.lerp(0xFFFFFFFF, 0xFFFF7070, hurtFlash);
				g.pose().pushMatrix();
				g.pose().translate(fx, fy);
				PlayerFaceRenderer.draw(g, p.getSkin(), 0, 0, Math.round(FACE), ColorUtil.fade(tint, a));
				g.pose().popMatrix();
			} else {
				Ui.rect(g, fx, fy, FACE, FACE, 5, Theme.SURFACE_RAISED);
				String letter = t.getName().getString().substring(0, 1).toUpperCase();
				Ui.textCentered(g, SdfFont.BOLD, letter, fx + FACE / 2, fy + 8, 14, Theme.first());
			}
			Ui.outline(g, fx - 0.5f, fy - 0.5f, FACE + 1, FACE + 1, 4, 1, 0x30FFFFFF);

			// имя и здоровье
			float tx = fx + FACE + 8, tw = W - tx - 8;
			String name = SdfFont.BOLD.ellipsizeRaw(t.getName().getString(), 8, tw); // имя цели — из игры, не переводим
			Ui.textRaw(g, SdfFont.BOLD, name, tx, 7, 8, Theme.TEXT);

			float max = Math.max(1f, t.getMaxHealth());
			float hp = t.getHealth();
			float abs = t.getAbsorptionAmount();
			shownHealth += (hp - shownHealth) * Math.min(1f, dt * 10f);
			// светлый «хвост» догоняет медленнее — видно, сколько снесли
			trailHealth = trailHealth < shownHealth ? shownHealth : trailHealth + (shownHealth - trailHealth) * Math.min(1f, dt * 2.5f);

			Ui.icon(g, Icons.HEART, tx + 3, 23.5f, 6, Theme.NEGATIVE);
			float hx = tx + 9 + Ui.text(g, SdfFont.MEDIUM, String.format("%.1f", hp + abs), tx + 9, 20, 7, Theme.TEXT);
			Ui.text(g, SdfFont.MEDIUM, " / " + String.format("%.0f", max), hx, 20, 6.5f, Theme.TEXT_DIM);
			if (m.showDistance.isOn() && mc.player != null && t != mc.player) {
				Ui.textRight(g, SdfFont.MEDIUM, String.format("%.1f м", t.distanceTo(mc.player)), W - 8, 20, 6.5f, Theme.TEXT_DIM);
			}

			float bx = tx, by = 32, bw = tw, bh = 4;
			Ui.rect(g, bx, by, bw, bh, 2, Theme.TRACK);
			float trailW = bw * Math.min(1f, trailHealth / max);
			float fill = bw * Math.min(1f, shownHealth / max);
			if (trailW > fill + 0.5f) Ui.rect(g, bx, by, trailW, bh, 2, 0x70FFFFFF);
			if (fill > 0.5f) Ui.gradientH(g, bx, by, Math.max(bh, fill), bh, 2, Theme.gradient(0), Theme.gradient(0.5));
			if (abs > 0) {
				float aw = bw * Math.min(1f, abs / max);
				Ui.rect(g, bx, by + bh + 1.5f, aw, 1.5f, 0.75f, Theme.WARNING);
			}

			if (m.showItems.isOn() && t instanceof Player p && a > 0.9f) {
				ItemStack[] stacks = {p.getMainHandItem(), p.getItemBySlot(EquipmentSlot.HEAD),
						p.getItemBySlot(EquipmentSlot.CHEST), p.getItemBySlot(EquipmentSlot.LEGS), p.getItemBySlot(EquipmentSlot.FEET)};
				float ix = W - 4;
				for (ItemStack st : stacks) {
					if (st.isEmpty()) continue;
					ix -= 13;
					g.pose().pushMatrix();
					g.pose().translate(ix, -14);
					g.pose().scale(0.75f, 0.75f);
					g.renderItem(st, 0, 0);
					g.pose().popMatrix();
				}
			}
			Ui.setAlpha(1f);
			g.pose().popMatrix();
		}
	}
}
