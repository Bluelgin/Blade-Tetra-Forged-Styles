package dev.bladetetra.easteregg;

import com.mojang.logging.LogUtils;
import mods.flammpfeil.slashblade.entity.EntityAbstractSummonedSword;
import mods.flammpfeil.slashblade.item.ItemSlashBlade;
import mods.flammpfeil.slashblade.registry.ComboStateRegistry;
import mods.flammpfeil.slashblade.util.AttackManager;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.*;
import java.util.*;

/** Real native melee -> LivingDamage -> native summoned sword flight/collision regression. */
final class SakuraConcertoSmoke {
    private final ServerPlayer actor;
    private final List<EntityAbstractSummonedSword> swords=new ArrayList<>();
    private final List<mods.flammpfeil.slashblade.entity.EntitySlashEffect> slashes=new ArrayList<>();
    private float meleeDamage,swordDamage,saDamage;
    private SakuraConcertoSmoke(ServerPlayer actor) {this.actor=actor;}
    @SubscribeEvent public void join(EntityJoinLevelEvent e) {
        if(e.getEntity() instanceof EntityAbstractSummonedSword sword&&sword.getOwner()==actor
                &&sword.getPersistentData().getBoolean("blade_tetra_sakura_concerto")) swords.add(sword);
        if(e.getEntity() instanceof mods.flammpfeil.slashblade.entity.EntitySlashEffect slash&&slash.getOwner()==actor) slashes.add(slash);
    }
    @SubscribeEvent(priority=EventPriority.HIGH) public void amplify(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        // Simulate another mod multiplying secondary damage before our final budget guard.
        if(e.getSource().getDirectEntity()==actor&&SoulLegacyDamageGuard.isSecondary(e.getSource())) e.setAmount(e.getAmount()*1000);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public void hit(LivingDamageEvent e) {
        if(e.getSource().getEntity()!=actor) return;
        if(e.getSource().getDirectEntity() instanceof EntityAbstractSummonedSword) swordDamage+=e.getAmount();
        else if(SoulLegacyDamageGuard.isSecondary(e.getSource())) saDamage+=e.getAmount();
        else meleeDamage=e.getAmount();
    }
    static void verify(ServerLevel level,ServerPlayer actor,ItemStack blade) {
        var probe=new SakuraConcertoSmoke(actor);MinecraftForge.EVENT_BUS.register(probe);
        var target=new Zombie(level);target.setNoAi(true);target.setNoGravity(true);
        target.moveTo(0,100,3,0,0);target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);target.setHealth(1000);
        level.addFreshEntity(target);actor.moveTo(0,100,0,0,0);actor.setOnGround(true);
        var damage=actor.getAttribute(Attributes.ATTACK_DAMAGE);double before=damage.getBaseValue();damage.setBaseValue(12);
        try {
            var state=blade.getCapability(ItemSlashBlade.BLADESTATE).orElseThrow(IllegalStateException::new);
            target.moveTo(0,100,30,0,0);check(!SakuraShardAttackService.validTarget(actor,target),"out-of-range target rejected");
            target.moveTo(0,100,3,0,0);
            var wall=new net.minecraft.core.BlockPos(0,101,1);var original=level.getBlockState(wall);
            try {level.setBlockAndUpdate(wall,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                check(!SakuraShardAttackService.validTarget(actor,target),"wall blocks targeting");}
            finally {level.setBlockAndUpdate(wall,original);}
            long at=level.getGameTime()+30;time(level,at);
            var tag=blade.getOrCreateTag();
            tag.putBoolean(SakuraStanceRules.DISPERSED,false);
            state.setComboSeq(ComboStateRegistry.COMBO_B1.getId());state.setLastActionTime(at);
            AttackManager.doMeleeAttack(actor,target,true,false,.244F);
            float condensedDamage=probe.meleeDamage;
            check(condensedDamage>0,"real condensed melee damages target");
            at+=30;time(level,at);
            service(actor); // Drop any expired condensed shot before checking the next stance.
            tag.putBoolean(SakuraStanceRules.DISPERSED,true);
            target.invulnerableTime=0;
            probe.meleeDamage=0;
            state.setComboSeq(ComboStateRegistry.COMBO_B1.getId());state.setLastActionTime(at);
            AttackManager.doMeleeAttack(actor,target,true,false,.244F);
            check(Math.abs(probe.meleeDamage-condensedDamage)<.001,"dispersed native melee retains full condensed damage");
            for(int t=1;t<7;t++) {time(level,at+t);service(actor);}
            check(probe.swords.isEmpty(),"native summoned sword waits for its release tick");
            time(level,at+7);service(actor);
            check(probe.swords.size()==1,"one native summoned sword emitted on the seventh tick");
            EntityAbstractSummonedSword sword=probe.swords.get(0);
            check(sword.getY()>target.getBoundingBox().maxY,"projectile starts above enemy head");
            check(SoulLegacyDamageGuard.isSecondary(sword.damageSources().indirectMagic(sword,actor)),"explicit secondary source marker");
            for(int t=SakuraShardAttackRules.FIRE_TICK+1;t<=12;t++) {
                time(level,at+t);if(!sword.isRemoved()) sword.tick();service(actor);
                SakuraShardAttackService.serverTick(new TickEvent.ServerTickEvent(TickEvent.Phase.END,()->true,level.getServer()));
            }
            check(probe.swordDamage>0,"native projectile collision deals real server damage");
            check(probe.swordDamage<=AwakenedAttackScaling.attack(actor)*.25+.0001,"effective damage respects the panel fraction");
            check(probe.swords.size()==1,"projectile hit cannot recursively emit another concerto");
            // Multiple native hits in one action cannot authorize further swords.
            for(int i=0;i<10;i++) AttackManager.doMeleeAttack(actor,target,true,false,.244F);
            for(int t=13;t<23;t++) {time(level,at+t);service(actor);}
            check(probe.swords.size()==1,"multihit action deduplicated");
            // An invalid/dead target cancels a pending emission.
            time(level,at+30);state.updateComboSeq(actor,ComboStateRegistry.COMBO_B2.getId());
            AttackManager.doMeleeAttack(actor,target,true,false,.244F);target.discard();
            for(int t=31;t<40;t++) {time(level,at+t);service(actor);}
            check(probe.swords.size()==1,"removed target cancels pending projectile");
            var victim=new Zombie(level);victim.setNoAi(true);victim.setNoGravity(true);victim.moveTo(0,100,2,0,0);
            victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);victim.setHealth(1000);level.addFreshEntity(victim);
            try {
                SakuraInfiniteDanceSA.end(actor);
                blade.getOrCreateTag().putBoolean(SakuraStanceRules.DISPERSED,false);SakuraEndlessFlow.reconcile(actor);
                blade.getOrCreateTag().putBoolean(SakuraStanceRules.DISPERSED,true);time(level,at+60);
                actor.getCapability(mods.flammpfeil.slashblade.capability.concentrationrank.CapabilityConcentrationRank.RANK_POINT)
                    .ifPresent(rank->{rank.setRawRankPoint(rank.getMaxCapacity());rank.setLastUpdte(level.getGameTime());});
                state.setComboSeq(ComboStateRegistry.NONE.getId());state.setLastActionTime(level.getGameTime());state.setTargetEntityId(victim.getId());
                state.doChargeAction(actor,40);check(SakuraInfiniteDanceSA.active(actor,blade),"SA for native real damage probe");
                probe.meleeDamage=0;probe.saDamage=0;long start=level.getGameTime();
                for(int t=0;t<=8;t++) {
                    time(level,start+t);SakuraEndlessFlow.reconcile(actor);
                    blade.getItem().inventoryTick(blade,level,actor,actor.getInventory().selected,true);
                    for(var slash:new ArrayList<>(probe.slashes)) if(!slash.isRemoved()) slash.tick();
                    SakuraInfiniteDanceSA.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,actor));
                }
                check(probe.meleeDamage>0,"input lock preserves native scoped melee damage during SA");
                check(probe.saDamage>0&&probe.saDamage<=AwakenedAttackScaling.attack(actor)*dev.bladetetra.config.GameplayConfig.SAKURA_SA_STAGE_FRACTION.get()+.001,"SA extra damage has independent per-stage budget");
                check(probe.swords.size()==1,"SA and normal projectile scheduling are mutually exclusive");
            } finally {victim.discard();SakuraInfiniteDanceSA.end(actor);probe.slashes.forEach(mods.flammpfeil.slashblade.entity.EntitySlashEffect::discard);}
            verifyRecallAndCondensed(level,actor,blade);
            damage.setBaseValue(60);
            time(level,level.getGameTime()+60);
            var highTarget=new Zombie(level);
            highTarget.setNoAi(true);highTarget.setNoGravity(true);
            highTarget.moveTo(0,100,3,0,0);
            highTarget.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            highTarget.getAttribute(Attributes.ARMOR).setBaseValue(0);
            highTarget.setHealth(1000);level.addFreshEntity(highTarget);
            try {
                tag.putBoolean(SakuraStanceRules.DISPERSED,true);
                probe.swords.clear();probe.swordDamage=0;
                long start=level.getGameTime();
                state.setComboSeq(ComboStateRegistry.COMBO_B1.getId());state.setLastActionTime(start);
                AttackManager.doMeleeAttack(actor,highTarget,true,false,.244F);
                time(level,start+4);service(actor);
                check(probe.swords.isEmpty(),"high-panel sword waits for its fifth tick");
                time(level,start+5);service(actor);
                check(probe.swords.size()==1,"high-panel sword fires two ticks sooner");
                var highSword=probe.swords.get(0);
                for(int tick=6;tick<=12;tick++) {
                    time(level,start+tick);
                    if(!highSword.isRemoved()) highSword.tick();
                    service(actor);
                }
                check(Math.abs(probe.swordDamage-AwakenedAttackScaling.attack(actor)*.25)<.01,
                        "high-panel collision deals the full panel fraction beyond the old six point cap");
            } finally {highTarget.discard();}
            LogUtils.getLogger().info("SAKURA_CONCERTO_SMOKE_PASS: native melee, real summoned sword collision, panel damage and sped-up launch, explicit secondary source, multihit deduplication, no recursive projectile, removed-target cancellation");
        } finally {
            SakuraShardAttackService.cancel(actor);target.discard();probe.swords.forEach(EntityAbstractSummonedSword::discard);
            damage.setBaseValue(before);MinecraftForge.EVENT_BUS.unregister(probe);
        }
    }
    private static void verifyRecallAndCondensed(ServerLevel level,ServerPlayer actor,ItemStack blade) {
        var victim=new Zombie(level);victim.setNoAi(true);victim.setNoGravity(true);
        victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);victim.setHealth(1000);
        victim.moveTo(0,100,3,0,0);level.addFreshEntity(victim);
        var state=blade.getCapability(ItemSlashBlade.BLADESTATE).orElseThrow(IllegalStateException::new);
        var tick=new TickEvent.PlayerTickEvent(TickEvent.Phase.END,actor);
        var shots=new ArrayList<EntityAbstractSummonedSword>();
        java.util.function.Consumer<EntityJoinLevelEvent> observer=e->{
            if(e.getEntity() instanceof EntityAbstractSummonedSword sword&&sword.getOwner()==actor
                    &&sword.getPersistentData().getBoolean("blade_tetra_sakura_concerto"))shots.add(sword);
        };
        MinecraftForge.EVENT_BUS.addListener(observer);
        try {
            time(level,level.getGameTime()+100);SakuraShardAttackService.cancel(actor);
            blade.getOrCreateTag().putBoolean(SakuraStanceRules.DISPERSED,false);
            blade.getOrCreateTag().putInt(SakuraStanceController.FRACTURE,0);
            state.setComboSeq(ComboStateRegistry.COMBO_B1.getId());state.setLastActionTime(level.getGameTime());
            AttackManager.doMeleeAttack(actor,victim,true,false,1F);
            SakuraShardAttackService.condensedShot(actor,blade,victim);
            SakuraShardAttackService.condensedShot(actor,blade,victim);
            long start=level.getGameTime();
            for(int t=1;t<=14;t++) {
                time(level,start+t);service(actor);
                for(var shot:shots)if(!shot.isRemoved())shot.tick();
            }
            check(shots.size()==1,"condensed shot uses real projectile and shares cooldown across repeated requests");
            check(!SakuraStanceController.dispersed(blade),"condensed projectile does not bypass fracture");
            time(level,level.getGameTime()+100);
            blade.getOrCreateTag().putBoolean(SakuraStanceRules.DISPERSED,true);
            state.setComboSeq(ComboStateRegistry.COMBO_B2.getId());state.setLastActionTime(level.getGameTime());
            var rank=actor.getCapability(mods.flammpfeil.slashblade.capability.concentrationrank.CapabilityConcentrationRank.RANK_POINT)
                    .orElseThrow(IllegalStateException::new);
            rank.setRawRankPoint(1000);rank.setLastUpdte(level.getGameTime());
            rank.addRankPoint(actor.damageSources().playerAttack(actor));
            long earned=rank.getRawRankPoint();
            check(earned>1000,"dispersed ordinary action earns reduced native Rank");
            rank.addRankPoint(actor.damageSources().playerAttack(actor));SakuraEndlessFlow.reconcile(actor);
            check(rank.getRawRankPoint()==earned,"multihit action shares Rank allowance and reconciliation preserves earnings");
            LogUtils.getLogger().info("SAKURA_RANK_SMOKE_PASS: ordinary gain={}, repeated action suppressed, earned Rank retained",earned-1000);
            victim.discard();SakuraRecallSmoke.verify(level,actor,blade);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(observer);victim.discard();shots.forEach(EntityAbstractSummonedSword::discard);
            SakuraShardAttackService.cancel(actor);
        }
    }
    private static void service(ServerPlayer p) {SakuraShardAttackService.tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));}
    private static void time(ServerLevel level,long t) {level.getServer().getWorldData().overworldData().setGameTime(t);}
    private static void check(boolean okay,String message) {if(!okay)throw new IllegalStateException(message);}
}
