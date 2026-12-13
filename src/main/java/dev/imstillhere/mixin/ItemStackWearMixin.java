/*
 * ItemStackWearMixin.java: soma o desgaste a mais (Fase 5, anti-farm) aos itens do JNPC ao vivo.
 *
 * Todo desgaste de item no jogo (bloco quebrado, golpe, flecha atirada, dano na armadura, uso de
 * enxada, isqueiro, tesoura...) passa por ItemStack.hurtAndBreak(quantia, mundo, quem usa, ao quebrar).
 * Lá dentro, na 1.21.1, o jogo pula itens Inquebráveis e o modo criativo e chama
 * EnchantmentHelper.processDurabilityChange, que aplica o encantamento Inquebrável (Unbreaking) e devolve
 * quantos pontos o item vai perder. Este mixin "embrulha" essa chamada: pega o número que ela devolve e,
 * se quem usa o item for um JNPC, soma o extra (ExtraWear).
 *
 * PORT PARA A 1.21.1: na 26.1.2 o ponto de encaixe era ItemStack.processDurabilityChange, que não existe
 * na 1.21.1. O número interceptado é o mesmo (o desgaste já com o Inquebrável), só o lugar mudou.
 *
 * POR QUE MIXIN (e não eventos): o NeoForge não tem evento de desgaste de item (conferido nos fontes do
 * NeoForge 21.1.268). Interceptar um ponto só cobre também as ferramentas, armas e armaduras de outros
 * mods, que usam o mesmo caminho.
 *
 * MIXIN: código que o Mixin "costura" dentro de uma classe do jogo quando ela carrega. @WrapOperation
 * (da biblioteca MixinExtras, que vem com o NeoForge) "embrulha" uma chamada feita dentro do método do
 * jogo: o mod recebe a chamada original, pode executá-la e trocar o resultado. Convive melhor com outros
 * mods que mexem no mesmo método do que trocar o método inteiro.
 *
 * CONEXÕES: listado em im_still_here.mixins.json; a conta (acumulador, config) fica em ExtraWear.
 */
package dev.imstillhere.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.imstillhere.jnpc.ExtraWear;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Mixin na classe {@link ItemStack} (uma pilha de itens no inventário).
 */
@Mixin(ItemStack.class)
public abstract class ItemStackWearMixin {

	/**
	 * Troca o desgaste calculado pelo jogo pelo desgaste com o extra do JNPC.
	 *
	 * <p>O hurtAndBreak tem três versões; a que recebe ServerPlayer e a que recebe o espaço do equipamento
	 * chamam esta, que recebe LivingEntity. O descritor completo escolhe só esta, por onde todas passam,
	 * para o extra não contar duas vezes.
	 *
	 * @param level    o mundo
	 * @param stack    o item (o mesmo do {@code this})
	 * @param amount   o desgaste pedido (antes do encantamento Inquebrável)
	 * @param original a chamada original (EnchantmentHelper.processDurabilityChange)
	 * @param owner    quem usa o item (pode ser nulo; parâmetro do hurtAndBreak, capturado com @Local)
	 * @return o desgaste final
	 */
	@WrapOperation(method = "hurtAndBreak(ILnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Ljava/util/function/Consumer;)V",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;processDurabilityChange(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;I)I"))
	private int imstillhere$jnpcExtraWear(ServerLevel level, ItemStack stack, int amount, Operation<Integer> original,
			@Local(argsOnly = true) LivingEntity owner) {
		int result = original.call(level, stack, amount);
		return ExtraWear.live(owner, stack, result);
	}
}
