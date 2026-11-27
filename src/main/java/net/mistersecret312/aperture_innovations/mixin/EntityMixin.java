package net.mistersecret312.aperture_innovations.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.datafixers.util.Pair;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.mistersecret312.aperture_innovations.capabilities.ApertureCapability;
import net.mistersecret312.aperture_innovations.data.portal.PortalLink;
import net.mistersecret312.aperture_innovations.entities.CubeEntity;
import net.mistersecret312.aperture_innovations.init.AttachmentTypeInit;
import net.mistersecret312.aperture_innovations.init.EntityInit;
import net.mistersecret312.aperture_innovations.init.ItemInit;
import net.mistersecret312.aperture_innovations.utilities.LaunchUtil;
import net.mistersecret312.aperture_innovations.utilities.PortalUtilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(Entity.class)
public abstract class EntityMixin
{
	@Shadow public abstract boolean onGround();

	@Shadow public abstract Vec3 getDeltaMovement();

	@Unique
	public boolean isHandlingPortalMove = false;

	@Unique
	private Vec3 lastClientMovement = null;

	@Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
	public void noSuffocation(CallbackInfoReturnable<Boolean> cir)
	{
		Entity entity = (Entity) (Object) this;

		Pair<UUID, Boolean> pair = PortalUtilities.getClosestPortal(entity);
		UUID id = pair.getFirst();
		boolean isPrimary = pair.getSecond();
		if(id == null)
			return;

		Vec3 portalPos = PortalUtilities.getPortalPos(entity.level(), id, isPrimary);
		Vec2 portalRot = PortalUtilities.getPortalRotation(entity.level(), id, isPrimary);

		AABB box = PortalUtilities.getPortalBoundingBox(portalPos, portalRot.x, portalRot.y);
		if(box.intersects(entity.getBoundingBox()))
			cir.setReturnValue(false);
	}

	@ModifyExpressionValue(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/entity/Entity;getBlockSpeedFactor()F"
			)
	)
	private float modifyFrictionValue(float original)
	{
		Entity entity = (Entity) (Object) this;
//		if(entity instanceof CubeEntity && !entity.onGround())
//			return 0.98f;

		return original;
	}

	@Inject(method = "move", at = @At("HEAD"), cancellable = true)
	private void tryingBetteR(MoverType type, Vec3 movement, CallbackInfo ci)
	{
		Entity entity = (Entity) (Object) this;
		if (entity.level().isClientSide())
			return;

		if (isHandlingPortalMove)
			return;

		if (type == MoverType.PLAYER)
			lastClientMovement = movement;

		ServerLevel serverLevel = (ServerLevel) entity.level();
		ApertureCapability aperture = entity.getData(AttachmentTypeInit.APERTURE);
		if (aperture == null)
			return;

		if (aperture.ignorePortalsTime > 0)
		{
			aperture.ignorePortalsTime--;
			return;
		}

		PortalLink closestLink = null;
		boolean isPrimaryPortal = true;
		double earliestT = 1.0;

		for (PortalLink link : PortalUtilities.getPortalLinks(serverLevel).values())
		{
			if (!link.isOpen())
				continue;

			double tPrimary = link.getPortalIntersectionFraction(entity, aperture, movement, true);
			if (tPrimary >= 0.0 && tPrimary < earliestT)
			{
				earliestT = tPrimary;
				closestLink = link;
				isPrimaryPortal = true;
			}

			double tSecondary = link.getPortalIntersectionFraction(entity, aperture, movement, false);
			if (tSecondary >= 0.0 && tSecondary < earliestT)
			{
				earliestT = tSecondary;
				closestLink = link;
				isPrimaryPortal = false;
			}
		}

		if (closestLink != null)
		{
			// The server simulates players on its own and can run a tick ahead of or behind the client, so its idea of
			// their speed is unreliable. Take the step the client will really take next, from the last one it reported.
			Vec3 entryVelocity = movement;
			if (entity instanceof ServerPlayer && type == MoverType.SELF && lastClientMovement != null)
				entryVelocity = new Vec3(movement.x(), LaunchUtil.nextStep(entity, lastClientMovement.y()), movement.z());

			isHandlingPortalMove = true;
			try
			{
				Vec3 firstPartMovement = movement.scale(earliestT);
				if (firstPartMovement.lengthSqr() > 0)
					entity.move(type, firstPartMovement);

				if (closestLink.executeSubTickTeleport(entity, serverLevel, isPrimaryPortal, earliestT, movement, entryVelocity, type))
				{
					double remainingT = 1.0 - earliestT;
					if (remainingT > 0)
					{
						// Finish the tick at the speed the entity left the portal with, which can differ from the speed it
						// went in with (see LaunchUtil)
						entity.move(type, entity.getDeltaMovement().scale(remainingT));
					}
					ci.cancel();
				}
			} finally {
				isHandlingPortalMove = false;
			}
		}
	}

	private double firstLengthSqr(Vec3 vec) {
		return vec.x * vec.x + vec.y * vec.y + vec.z * vec.z;
	}
}
