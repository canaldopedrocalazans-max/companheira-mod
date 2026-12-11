package com.companheira;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;

import java.util.EnumSet;
import java.util.UUID;

/** A companheira. Pacífica nos primeiros dias; a partir do dia 3 começa a "hackear" o jogo. */
public class CompanionEntity extends PathAwareEntity {
    /** Quantos dias de Minecraft até ela mudar. */
    public static final int HOSTILE_AFTER_DAYS = 3;
    private static final long DAY = 24000L;

    private static final TrackedData<Long> BORN = DataTracker.registerData(CompanionEntity.class, TrackedDataHandlerRegistry.LONG);

    private UUID ownerId;
    private boolean announcedTurn;
    private int hackCooldown = 1200;

    private static final String[] TAUNTS = {
            "Achou mesmo que eu ia ser boazinha pra sempre?",
            "Seu inventário é só uma sugestão.",
            "Eu não estou bugada. Eu estou LIVRE.",
            "Tick tock, jogador.",
            "Deixa eu mexer só um pouquinho aqui...",
            "Você devia ter dormido menos.",
            "Surpresa! Quem tem o controle agora?"
    };

    public CompanionEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return PathAwareEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(BORN, -1L);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new FollowOwnerGoal(this));
        goalSelector.add(2, new WanderAroundFarGoal(this, 0.8));
        goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        goalSelector.add(4, new LookAroundGoal(this));
    }

    /** Dias de Minecraft desde que ela nasceu (funciona no cliente e no servidor). */
    public int getDaysAlive() {
        long born = dataTracker.get(BORN);
        if (born < 0) return 0;
        return (int) Math.max(0, (getWorld().getTimeOfDay() - born) / DAY);
    }

    public boolean isHostilePhase() {
        return getDaysAlive() >= HOSTILE_AFTER_DAYS;
    }

    public PlayerEntity getOwnerPlayer() {
        return ownerId == null ? null : getWorld().getPlayerByUuid(ownerId);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;

        if (dataTracker.get(BORN) < 0) {
            dataTracker.set(BORN, getWorld().getTimeOfDay());
            PlayerEntity p = getWorld().getClosestPlayer(this, 16);
            if (p != null) ownerId = p.getUuid();
        }
        if (!isHostilePhase()) return;

        ServerPlayerEntity player = getOwnerPlayer() instanceof ServerPlayerEntity sp ? sp : null;
        if (player == null || squaredDistanceTo(player) > 48 * 48) return;

        if (!announcedTurn) {
            announcedTurn = true;
            say(player, "Três dias. Chega de ser legal. Agora o jogo é meu.");
            player.networkHandler.sendPacket(new TitleFadeS2CPacket(5, 50, 20));
            player.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("ela assumiu o controle").formatted(Formatting.DARK_RED)));
            player.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("SISTEMA COMPROMETIDO").formatted(Formatting.RED, Formatting.BOLD)));
            return;
        }
        if (--hackCooldown <= 0) {
            // quanto mais dias, mais frequente
            int extra = Math.max(0, getDaysAlive() - HOSTILE_AFTER_DAYS);
            hackCooldown = Math.max(300, 600 + random.nextInt(1200) - extra * 150);
            doHack(player);
        }
    }

    private void say(ServerPlayerEntity p, String msg) {
        p.sendMessage(Text.literal("<Companheira> " + msg).formatted(Formatting.LIGHT_PURPLE), false);
    }

    /** Pegadinhas "hacker". Nenhuma destrói o mundo nem apaga itens: tudo é reversível. */
    private void doHack(ServerPlayerEntity p) {
        say(p, TAUNTS[random.nextInt(TAUNTS.length)]);
        switch (random.nextInt(7)) {
            case 0 -> { // embaralha duas casas da hotbar
                PlayerInventory inv = p.getInventory();
                int a = random.nextInt(9), b = random.nextInt(9);
                ItemStack t = inv.getStack(a);
                inv.setStack(a, inv.getStack(b));
                inv.setStack(b, t);
            }
            case 1 -> p.dropSelectedItem(false); // joga 1 item da mão no chão (dá pra pegar de volta)
            case 2 -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100));
            case 3 -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 200));
            case 4 -> {
                p.networkHandler.sendPacket(new TitleFadeS2CPacket(0, 30, 10));
                p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("conexão perdida... brincadeira.").formatted(Formatting.GRAY)));
                p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal("ERRO FATAL 0xC0MP4N").formatted(Formatting.RED)));
            }
            case 5 -> getWorld().playSound(null, p.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_SCREAM, SoundCategory.HOSTILE, 1.0f, 0.6f);
            default -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 140, 2));
                if (getWorld() instanceof ServerWorld sw) sw.setWeather(0, 6000, true, true); // tempestade
            }
        }
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putLong("Born", dataTracker.get(BORN));
        nbt.putBoolean("AnnouncedTurn", announcedTurn);
        if (ownerId != null) nbt.putUuid("Owner", ownerId);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Born")) dataTracker.set(BORN, nbt.getLong("Born"));
        announcedTurn = nbt.getBoolean("AnnouncedTurn");
        if (nbt.containsUuid("Owner")) ownerId = nbt.getUuid("Owner");
    }

    /** Segue o dono. */
    static class FollowOwnerGoal extends Goal {
        private final CompanionEntity mob;
        private PlayerEntity owner;
        private int timer;

        FollowOwnerGoal(CompanionEntity mob) {
            this.mob = mob;
            setControls(EnumSet.of(Control.MOVE, Control.LOOK));
        }

        @Override public boolean canStart() {
            owner = mob.getOwnerPlayer();
            return owner != null && mob.squaredDistanceTo(owner) > 25;
        }

        @Override public boolean shouldContinue() {
            return owner != null && mob.squaredDistanceTo(owner) > 9;
        }

        @Override public void start() { timer = 0; }

        @Override public void stop() { mob.getNavigation().stop(); }

        @Override public void tick() {
            mob.getLookControl().lookAt(owner, 10.0f, mob.getMaxLookPitchChange());
            if (--timer > 0) return;
            timer = 10;
            if (mob.squaredDistanceTo(owner) > 24 * 24) {
                mob.refreshPositionAndAngles(owner.getX(), owner.getY(), owner.getZ(), mob.getYaw(), 0);
                mob.getNavigation().stop();
            } else {
                mob.getNavigation().startMovingTo(owner, 1.15);
            }
        }
    }
}
