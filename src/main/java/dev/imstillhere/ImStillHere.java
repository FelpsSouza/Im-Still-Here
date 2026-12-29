/*
 * ImStillHere.java: o ponto de entrada do mod.
 *
 * O NeoForge procura, dentro do .jar, a classe marcada com @Mod e cria um objeto dela quando o jogo
 * carrega os mods. O construtor desta classe é o primeiro código do mod a rodar; é daqui que os
 * outros arquivos são ligados ao jogo (eventos, comandos, dados salvos).
 *
 * Comece a leitura do código por aqui.
 */
package dev.imstillhere;

import com.mojang.logging.LogUtils;
import dev.imstillhere.ai.CombatEvents;
import dev.imstillhere.ai.HarvestWork;
import dev.imstillhere.ai.PlantPicking;
import dev.imstillhere.bag.BackpackNotice;
import dev.imstillhere.bag.BagDelivery;
import dev.imstillhere.bag.ExpeditionBag;
import dev.imstillhere.bag.ExpeditionChest;
import dev.imstillhere.bag.OverflowChests;
import dev.imstillhere.book.ToDoListBook;
import dev.imstillhere.command.ImStillHereCommand;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.data.LegacyNameMigration;
import dev.imstillhere.data.ModAttachments;
import dev.imstillhere.jnpc.FarSimulation;
import dev.imstillhere.jnpc.JnpcManager;
import dev.imstillhere.jnpc.JnpcPresence;
import dev.imstillhere.jnpc.RadarExport;
import dev.imstillhere.jnpc.JnpcMessages;
import dev.imstillhere.jnpc.JnpcXpOrbs;
import dev.imstillhere.network.ModNetwork;
import dev.imstillhere.task.HuntTargetAliases;
import dev.imstillhere.task.TargetAliases;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Classe principal do mod I'm Still Here.
 *
 * <p>A anotação {@code @Mod} diz ao NeoForge que esta é a classe de entrada. O valor entre parênteses
 * precisa ser igual ao {@code modId} do arquivo {@code neoforge.mods.toml} (que vem do
 * {@code mod_id} do {@code gradle.properties}).
 */
@Mod(ImStillHere.MOD_ID)
public final class ImStillHere {

	/**
	 * Identificador do mod. Usado como "namespace" de tudo o que o mod cria (ex.: {@code im_still_here:jnpcs}).
	 * Se mudar, mude também o {@code mod_id} no {@code gradle.properties}.
	 */
	public static final String MOD_ID = "im_still_here";

	/** Logger do mod: escreve no log do jogo/servidor (logs/latest.log), com o nome da classe na linha. */
	public static final Logger LOGGER = LogUtils.getLogger();

	/**
	 * Chamado pelo NeoForge uma única vez, ao carregar o mod (no cliente e no servidor).
	 *
	 * <p>O NeoForge entrega dois parâmetros automaticamente:
	 * <ul>
	 *   <li>{@code modEventBus}: o "event bus do mod". Um event bus é um quadro de avisos: o jogo publica
	 *       eventos ("o servidor ligou", "um jogador saiu") e quem se inscreveu é chamado. O bus do mod
	 *       só recebe eventos do CARREGAMENTO (registros, configuração). Os eventos do JOGO em si
	 *       chegam por outro quadro, o {@code NeoForge.EVENT_BUS}.</li>
	 *   <li>{@code modContainer}: informações do próprio mod (id, versão, config).</li>
	 * </ul>
	 *
	 * @param modEventBus event bus de carregamento do mod
	 * @param modContainer dados do mod carregado
	 */
	public ImStillHere(IEventBus modEventBus, ModContainer modContainer) {
		// Mundos do 0.6.0-alpha (quando o mod se chamava I Still Here): copia a config com o nome antigo
		// para o novo ANTES de registrar, para o NeoForge achar os ajustes do host. Ver LegacyNameMigration.
		LegacyNameMigration.copyLegacyConfigs();

		// Config do servidor (config/im_still_here-server.toml). O NeoForge cria e lê o arquivo
		// sozinho, pouco antes de o servidor ligar. Ver ImStillHereConfig.
		modContainer.registerConfig(ModConfig.Type.SERVER, ImStillHereConfig.SPEC);

		// Registros (bus do mod): os attachments (dados extras presos ao jogador, como "livro já entregue").
		ModAttachments.register(modEventBus);

		// Evento de CARREGAMENTO (bus do mod): registra o canal de rede que torna o mod obrigatório no cliente.
		modEventBus.addListener(ModNetwork::onRegisterPayloads);

		// Eventos do JOGO (NeoForge.EVENT_BUS). addListener descobre qual evento ouvir pelo tipo do
		// parâmetro do método (ex.: onServerStarting recebe ServerStartingEvent).

		// Mundos do 0.6.0-alpha: copia os arquivos de dados da pasta antiga antes de o mundo carregar.
		NeoForge.EVENT_BUS.addListener(LegacyNameMigration::onServerAboutToStart);

		// Ciclo de vida do servidor: ligando, ligado, desligando.
		NeoForge.EVENT_BUS.addListener(JnpcManager::onServerStarting);
		NeoForge.EVENT_BUS.addListener(JnpcManager::onServerStarted);
		NeoForge.EVENT_BUS.addListener(JnpcManager::onServerStopping);

		// Jogadores saindo e entrando.
		NeoForge.EVENT_BUS.addListener(JnpcManager::onPlayerLoggedOut);
		NeoForge.EVENT_BUS.addListener(JnpcManager::onPlayerLoggedIn);
		// Prioridade ALTA: aplica o tempo passado longe no jogador antes da entrega da bolsa (BagDelivery).
		NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, FarSimulation::onPlayerLoggedIn);
		// Prioridade BAIXA: o Diário de Expedição encerra a sessão do JNPC depois de todos os outros (a conta
		// longe e o Pedido de Socorro ainda deixam anotações no login). Ver JournalRecorder.
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, dev.imstillhere.journal.JournalRecorder::onPlayerLoggedIn);
		// Diário que não coube no inventário: tentado de novo a cada 5 s.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.journal.JournalBook::onPlayerTick);
		// Troca de dimensão: o JNPC precisa avisar o jogo de que terminou; o "seguir" usa a do alvo.
		NeoForge.EVENT_BUS.addListener(JnpcManager::onPlayerChangedDimension);
		// Dano no JNPC: o golpe que mataria vira viagem para casa; quem bate vira alvo da autodefesa.
		NeoForge.EVENT_BUS.addListener(CombatEvents::onLivingDamagePre);
		NeoForge.EVENT_BUS.addListener(CombatEvents::onLivingDamagePost);
		// Golpe em área da espada: desligado quando pegaria alguém que o JNPC não deve ferir.
		NeoForge.EVENT_BUS.addListener(CombatEvents::onSweepAttack);
		// Sem raid com o jogador offline: o JNPC recusa o Presságio de Raid.
		NeoForge.EVENT_BUS.addListener(CombatEvents::onEffectApplicable);
		// Homem do Fim: com pouca chance de vencer, o JNPC olha para os pés dele em vez de provocá-lo.
		NeoForge.EVENT_BUS.addListener(CombatEvents::onEnderManAnger);
		// Orbes de XP não voam até o JNPC (ele não as pega; ficariam girando em volta dele).
		NeoForge.EVENT_BUS.addListener(JnpcXpOrbs::onXpOrbTargeting);
		// ...e nenhuma coleta de orbe dá XP ao JNPC, nem a de ímãs de mods que pulam o PlayerTouchMixin.
		NeoForge.EVENT_BUS.addListener(JnpcXpOrbs::onPickupXp);
		// Fase 5, etapa 6: nenhum Phantom nasce por causa de um JNPC.
		NeoForge.EVENT_BUS.addListener(JnpcPresence::onSpawnPhantoms);
		// Primeiro login: entrega do livro To Do List.
		NeoForge.EVENT_BUS.addListener(ToDoListBook::onPlayerLoggedIn);
		// Bolsa de expedição (Fase 3): o que o JNPC quebra vai para a bolsa; o jogador a recebe no login;
		// o que não couber vai para um baú de sobra, que só o jogador abre primeiro e ninguém quebra.
		NeoForge.EVENT_BUS.addListener(ExpeditionBag::onBlockDrops);
		// Drops e XP dos mobs que o JNPC mata (etapa 7b): também para a bolsa.
		NeoForge.EVENT_BUS.addListener(ExpeditionBag::onLivingDrops);
		NeoForge.EVENT_BUS.addListener(ExpeditionBag::onLivingExperienceDrop);
		NeoForge.EVENT_BUS.addListener(BagDelivery::onPlayerLoggedIn);
		// Aviso da mochila nunca aberta (o JNPC só usa a mochila depois da primeira abertura).
		NeoForge.EVENT_BUS.addListener(BackpackNotice::onPlayerTick);
		NeoForge.EVENT_BUS.addListener(BackpackNotice::onPlayerLoggedOut);
		// Expedição (Fase 5): biomas e estruturas são desbloqueados quando o jogador real pisa neles.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.ExpeditionPlaces::onPlayerTick);
		// Escavação (Fase 6, evento 7): bloco suspeito colocado por alguém ganha uma marca e não entra na foto.
		// LOWEST: depois dos mods de proteção, que podem cancelar a colocação (cancelado = nada é marcado).
		NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, dev.imstillhere.jnpc.ExpeditionPlaces::onBlockPlaced);
		NeoForge.EVENT_BUS.addListener(OverflowChests::onRightClickBlock);
		NeoForge.EVENT_BUS.addListener(OverflowChests::onBreakBlock);
		NeoForge.EVENT_BUS.addListener(OverflowChests::onServerTick);
		// Escolha do Baú de Expedição (Shift + botão direito com o livro). Prioridade BAIXA: os mods de
		// claim, na prioridade normal, cancelam o clique antes, e um clique cancelado não chega aqui.
		NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ExpeditionChest::onRightClickBlock);
		// Colheita da patrulha: o JNPC não pisoteia a terra arada.
		NeoForge.EVENT_BUS.addListener(HarvestWork::onFarmlandTrample);
		// Frutas colhidas com o botão direito vão para a bolsa (ver PlantPicking).
		NeoForge.EVENT_BUS.addListener(PlantPicking::onEntityJoinLevel);
		// Arquivo de apelidos de minerar/coletar ("carvão" = #c:ores/coal), lido com os dados do
		// mundo e de novo a cada /reload.
		NeoForge.EVENT_BUS.addListener(TargetAliases::onAddReloadListeners);
		// Apelidos de animais da tarefa "caçar" (etapa 7c).
		NeoForge.EVENT_BUS.addListener(HuntTargetAliases::onAddReloadListeners);
		// Falas do JNPC (saídas por fome e bolsa cheia, desistência do "seguir"), em datapack.
		NeoForge.EVENT_BUS.addListener(JnpcMessages::onAddReloadListeners);
		// Trechos do Diário de Expedição (Fase 6, evento 2), em datapack.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.journal.JournalTexts::onAddReloadListeners);
		// Elites e invasores do Apotheosis nas lutas longe (Fase 5, A4): lê os dados dele, se existirem.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.ApothMobs::onAddReloadListeners);
		// Dragões por estrutura (Fase 5): idade, despojos; data/<namespace>/jnpc_dragons/.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.DragonRules::onAddReloadListeners);

		// Fim de cada tick do servidor (20 por segundo): onde os JNPCs são criados com segurança.
		NeoForge.EVENT_BUS.addListener(JnpcManager::onServerTick);
		// Radar (fora do jogo): arquivo com o estado dos JNPCs, com radar.enabled ligado.
		NeoForge.EVENT_BUS.addListener(RadarExport::onServerTick);

		// Fase 6, evento 1 (Pedido de Socorro): limpeza no início do servidor, monstros da emboscada que não
		// somem enquanto o pedido está ativo (e que saem do mundo se sobrarem sem pedido) e o login do
		// jogador do JNPC no meio de um pedido. O andamento roda no tick do JnpcManager.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.event.SosEvents::onServerStarted);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.event.SosEvents::onMobDespawn);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.event.SosEvents::onEntityJoinLevel);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.event.SosEvents::onPlayerLoggedIn);
		// Mortes dos monstros da emboscada, dano tomado pelo JNPC e quem ajudou.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.event.SosEvents::onLivingDeath);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.event.SosEvents::onLivingDamagePost);

		// Debug Status Viewer (/ish debug status): texto acima dos JNPCs, só por pacotes de rede para quem
		// ligou. Os eventos de "começou/parou de ver uma entidade" criam e apagam o texto no cliente.
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.StatusViewer::onStartTracking);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.StatusViewer::onStopTracking);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.StatusViewer::onPlayerLoggedOut);
		NeoForge.EVENT_BUS.addListener(dev.imstillhere.jnpc.StatusViewer::onServerTick);

		// Comandos de depuração /ish (só OPs).
		NeoForge.EVENT_BUS.addListener(ImStillHereCommand::onRegisterCommands);

		LOGGER.info("I'm Still Here loaded");
	}
}
