package com.harold.groundzero.item;

import com.harold.groundzero.ModContent;
import com.harold.groundzero.entity.BombEntity;
import com.harold.groundzero.weapon.Fuze;
import com.harold.groundzero.weapon.Weapon;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A gun that fires nuclear rounds: the Davy Crockett recoilless rifle (M388) or the M65 Atomic
 * Cannon (W9, W48). The round leaves at its real muzzle velocity, flies a ballistic arc under real
 * gravity and arms itself two seconds out, so it cannot go off on top of the crew.
 */
public class LauncherItem extends Item {
    private final Weapon[] rounds;
    /** muzzle velocity, m/s */
    private final double muzzle;

    public LauncherItem(Properties p, double muzzle, Weapon... rounds) {
        super(p);
        this.muzzle = muzzle;
        this.rounds = rounds;
    }

    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack ammo = ItemStack.EMPTY;
        Weapon round = null;
        for (Weapon w : rounds) {
            for (int i = 0; i < player.getInventory().getContainerSize() && round == null; i++) {
                ItemStack s = player.getInventory().getItem(i);
                if (s.is(ModContent.weaponItem(w))) {
                    ammo = s;
                    round = w;
                }
            }
        }
        if (round == null && player.getAbilities().instabuild) round = rounds[0];
        if (round == null) {
            if (!level.isClientSide) player.displayClientMessage(Component.literal("No round loaded"), true);
            return net.minecraft.world.InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        if (level.isClientSide) return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        Fuze set = ammo.isEmpty() ? Fuze.factory(round) : BombItem.fuze(ammo);
        // firing arms the round: its own fuze setting, safeties off
        Fuze live = new Fuze(set.mode() == Fuze.Mode.AIRBURST ? Fuze.Mode.AIRBURST : Fuze.Mode.CONTACT, set.yield(), set.height(), set.timer(), true, true);
        BombEntity b = BombEntity.create(level, round, live);
        Vec3 look = player.getLookAngle();
        Vec3 at = player.getEyePosition().add(look.scale(2.5));
        b.moveTo(at.x, at.y, at.z, player.getYRot(), player.getXRot());
        b.release(look.scale(muzzle / 20.0).add(player.getDeltaMovement()));
        level.addFreshEntity(b);
        if (!ammo.isEmpty() && !player.getAbilities().instabuild) ammo.shrink(1);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.5F, 1.6F);
        player.getCooldowns().addCooldown(this, 60);
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
