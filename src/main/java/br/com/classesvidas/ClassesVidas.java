package br.com.classesvidas;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public class ClassesVidas extends JavaPlugin implements Listener, CommandExecutor {

    private static final String CLASSE_SOBREVIVENTE = "sobrevivente";
    private static final String CLASSE_PAGAO = "pagao";
    private static final String TEAM_SOBREVIVENTE = "cv_sobrev";
    private static final String TEAM_PAGAO = "cv_pagao";
    private static final SecureRandom RANDOM = new SecureRandom();

    private File dadosFile;
    private FileConfiguration dadosConfig;
    private File spawnsFile;
    private FileConfiguration spawnsConfig;

    private final Map<UUID, Scoreboard> scoreboards = new HashMap<>();

    private boolean nickPermitirJogadores;
    private int nickMinimo;
    private int nickMaximo;
    private Pattern regexPermitido;

    private boolean tabEsconderNicks;
    private String tabTextoOculto;

    private int vidasIniciais;
    private int maxVidas;
    private boolean permitirDoarVida;
    private String nomeClasseSobrevivente;
    private String corRawSobrevivente;
    private String objetivoSobrevivente;
    private String nomeClassePagao;
    private String corRawPagao;
    private String objetivoPagao;

    private boolean pagaoSpawnAleatorio;
    private int raioExclusaoIgreja;
    private int raioMaximoPagao;
    private boolean permitirComandoSpawn;

    private boolean scoreboardAtivo;
    private String scoreboardTitulo;
    private String scoreboardSeparador;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();

        carregarConfiguracoes();
        carregarArquivos();

        getServer().getPluginManager().registerEvents(this, this);

        registrarComando("darvida");
        registrarComando("vida");
        registrarComando("classe");
        registrarComando("nick");
        registrarComando("setspawnsobrevivente");
        registrarComando("setspawnpagao");
        registrarComando("spawn");
        registrarComando("classesreload");

        for (Player player : Bukkit.getOnlinePlayers()) {
            garantirDadosJogador(player.getUniqueId());
        }
        atualizarTodosScoreboardsETimes();

        getLogger().info("ClassesVidas v1.0.0 ativado!");
    }

    @Override
    public void onDisable() {
        salvarDados();
        salvarSpawns();
    }

    private void registrarComando(String nome) {
        if (getCommand(nome) != null) {
            getCommand(nome).setExecutor(this);
        }
    }

    private void carregarConfiguracoes() {
        reloadConfig();
        FileConfiguration cfg = getConfig();

        nickPermitirJogadores = cfg.getBoolean("nick.permitir-jogadores", true);
        nickMinimo = cfg.getInt("nick.tamanho-minimo", 3);
        nickMaximo = cfg.getInt("nick.tamanho-maximo", 16);
        String regex = cfg.getString("nick.regex-permitido", "^[\\p{L}0-9_ ]+$");
        regexPermitido = Pattern.compile(regex);

        tabEsconderNicks = cfg.getBoolean("tab.esconder-nicks", true);
        tabTextoOculto = cfg.getString("tab.texto-oculto", " ");

        vidasIniciais = Math.max(1, cfg.getInt("classes.vidas-iniciais", 3));
        maxVidas = Math.max(vidasIniciais, cfg.getInt("classes.max-vidas", 3));
        permitirDoarVida = cfg.getBoolean("classes.permitir-doar-vida", true);

        nomeClasseSobrevivente = cfg.getString("classes.sobrevivente.nome", "Sobrevivente");
        corRawSobrevivente = cfg.getString("classes.sobrevivente.cor", "&a");
        objetivoSobrevivente = cfg.getString("classes.sobrevivente.objetivo", "Fuja dos pagãos!");

        nomeClassePagao = cfg.getString("classes.pagao.nome", "Pagão");
        corRawPagao = cfg.getString("classes.pagao.cor", "&4");
        objetivoPagao = cfg.getString("classes.pagao.objetivo", "Mate os sobreviventes!");

        pagaoSpawnAleatorio = cfg.getBoolean("spawn.pagao-aleatorio", true);
        raioExclusaoIgreja = Math.max(10, cfg.getInt("spawn.raio-exclusao-igreja", 80));
        raioMaximoPagao = Math.max(raioExclusaoIgreja + 50, cfg.getInt("spawn.raio-maximo-pagao", 600));
        permitirComandoSpawn = cfg.getBoolean("spawn.permitir-comando-spawn", true);

        scoreboardAtivo = cfg.getBoolean("scoreboard.ativo", true);
        scoreboardTitulo = traduzirCor(cfg.getString("scoreboard.titulo", "&6&lSTATUS DO JOGADOR"));
        scoreboardSeparador = traduzirCor(cfg.getString("scoreboard.separador", "&7&m----------------"));
    }

    private void carregarArquivos() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        dadosFile = criarOuAbrir("dados.yml");
        dadosConfig = YamlConfiguration.loadConfiguration(dadosFile);

        spawnsFile = criarOuAbrir("spawns.yml");
        spawnsConfig = YamlConfiguration.loadConfiguration(spawnsFile);
    }

    private File criarOuAbrir(String nomeArquivo) {
        File file = new File(getDataFolder(), nomeArquivo);
        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Nao foi possivel criar " + nomeArquivo + ": " + e.getMessage());
            }
        }
        return file;
    }

    private void salvarDados() {
        salvarYaml(dadosConfig, dadosFile, "dados.yml");
    }

    private void salvarSpawns() {
        salvarYaml(spawnsConfig, spawnsFile, "spawns.yml");
    }

    private void salvarYaml(FileConfiguration config, File file, String nome) {
        try {
            if (config != null && file != null) {
                config.save(file);
            }
        } catch (IOException e) {
            getLogger().severe("Nao foi possivel salvar " + nome + ": " + e.getMessage());
        }
    }

    private String msg(String chave) {
        String raw = getConfig().getString("mensagens." + chave);
        return traduzirCor(raw == null ? "" : raw);
    }

    private String traduzirCor(String texto) {
        return ChatColor.translateAlternateColorCodes('&', texto == null ? "" : texto);
    }

    private ChatColor extrairChatColor(String raw, ChatColor fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        String translated = traduzirCor(raw);
        for (int i = 0; i < translated.length() - 1; i++) {
            if (translated.charAt(i) == ChatColor.COLOR_CHAR) {
                ChatColor c = ChatColor.getByChar(translated.charAt(i + 1));
                if (c != null && c.isColor()) {
                    return c;
                }
            }
        }
        return fallback;
    }

    private String getCorClasse(String classe) {
        return CLASSE_PAGAO.equalsIgnoreCase(classe) ? traduzirCor(corRawPagao) : traduzirCor(corRawSobrevivente);
    }

    private String getNomeClasse(String classe) {
        return CLASSE_PAGAO.equalsIgnoreCase(classe) ? nomeClassePagao : nomeClasseSobrevivente;
    }

    private String getObjetivoClasse(String classe) {
        return CLASSE_PAGAO.equalsIgnoreCase(classe) ? objetivoPagao : objetivoSobrevivente;
    }

    private String getNickOverride(UUID uuid) {
        return dadosConfig.getString("jogadores." + uuid.toString() + ".nick");
    }

    private String getNomeExibido(Player player) {
        String nick = getNickOverride(player.getUniqueId());
        if (nick != null && !nick.isBlank()) {
            return nick;
        }
        // Respeita o nome permanente vindo de outro plugin (ex: NomePermanente)
        String display = ChatColor.stripColor(player.getDisplayName());
        if (display != null && !display.isBlank()) {
            return display;
        }
        return player.getName();
    }

    private void garantirDadosJogador(UUID uuid) {
        String base = "jogadores." + uuid.toString();
        boolean alterado = false;
        if (!dadosConfig.contains(base + ".classe")) {
            dadosConfig.set(base + ".classe", CLASSE_SOBREVIVENTE);
            alterado = true;
        }
        if (!dadosConfig.contains(base + ".vidas")) {
            String classe = dadosConfig.getString(base + ".classe", CLASSE_SOBREVIVENTE);
            dadosConfig.set(base + ".vidas", CLASSE_PAGAO.equalsIgnoreCase(classe) ? 0 : vidasIniciais);
            alterado = true;
        }
        if (alterado) {
            salvarDados();
        }
    }

    private String getClasse(UUID uuid) {
        garantirDadosJogador(uuid);
        String c = dadosConfig.getString("jogadores." + uuid.toString() + ".classe", CLASSE_SOBREVIVENTE);
        return CLASSE_PAGAO.equalsIgnoreCase(c) ? CLASSE_PAGAO : CLASSE_SOBREVIVENTE;
    }

    private int getVidas(UUID uuid) {
        garantirDadosJogador(uuid);
        return Math.max(0, dadosConfig.getInt("jogadores." + uuid.toString() + ".vidas", vidasIniciais));
    }

    private void setClasse(UUID uuid, String classe, int vidas) {
        String normalizada = CLASSE_PAGAO.equalsIgnoreCase(classe) ? CLASSE_PAGAO : CLASSE_SOBREVIVENTE;
        String base = "jogadores." + uuid.toString();
        dadosConfig.set(base + ".classe", normalizada);
        dadosConfig.set(base + ".vidas", CLASSE_PAGAO.equals(normalizada) ? 0 : Math.max(0, vidas));
        salvarDados();
    }

    private void setVidas(UUID uuid, int vidas) {
        dadosConfig.set("jogadores." + uuid.toString() + ".vidas", Math.max(0, vidas));
        salvarDados();
    }

    // --- Identidade Visual: Cor, Tab e Nametag ---
    private void aplicarIdentidadeVisual(Player player) {
        String classe = getClasse(player.getUniqueId());
        String cor = getCorClasse(classe);
        String nomeExibido = getNomeExibido(player);

        player.setDisplayName(cor + nomeExibido + ChatColor.RESET);
        if (tabEsconderNicks) {
            player.setPlayerListName(tabTextoOculto);
        } else {
            player.setPlayerListName(cor + nomeExibido);
        }
    }

    private Scoreboard obterOuCriarScoreboard(Player player) {
        UUID uuid = player.getUniqueId();
        Scoreboard board = scoreboards.get(uuid);
        if (board != null) {
            return board;
        }
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) {
            return null;
        }
        board = manager.getNewScoreboard();
        scoreboards.put(uuid, board);
        player.setScoreboard(board);
        return board;
    }

    private void configurarTimesNoScoreboard(Scoreboard board) {
        Team teamSob = board.getTeam(TEAM_SOBREVIVENTE);
        if (teamSob == null) {
            teamSob = board.registerNewTeam(TEAM_SOBREVIVENTE);
        }
        teamSob.setColor(extrairChatColor(corRawSobrevivente, ChatColor.GREEN));
        teamSob.setPrefix(traduzirCor(corRawSobrevivente));
        teamSob.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);

        Team teamPag = board.getTeam(TEAM_PAGAO);
        if (teamPag == null) {
            teamPag = board.registerNewTeam(TEAM_PAGAO);
        }
        teamPag.setColor(extrairChatColor(corRawPagao, ChatColor.DARK_RED));
        teamPag.setPrefix(traduzirCor(corRawPagao));
        teamPag.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);

        for (Player online : Bukkit.getOnlinePlayers()) {
            String entry = online.getName();
            if (CLASSE_PAGAO.equals(getClasse(online.getUniqueId()))) {
                if (teamSob.hasEntry(entry)) {
                    teamSob.removeEntry(entry);
                }
                if (!teamPag.hasEntry(entry)) {
                    teamPag.addEntry(entry);
                }
            } else {
                if (teamPag.hasEntry(entry)) {
                    teamPag.removeEntry(entry);
                }
                if (!teamSob.hasEntry(entry)) {
                    teamSob.addEntry(entry);
                }
            }
        }
    }

    private void atualizarScoreboardJogador(Player player) {
        Scoreboard board = obterOuCriarScoreboard(player);
        if (board == null) {
            return;
        }
        configurarTimesNoScoreboard(board);

        Objective antigo = board.getObjective("cv_panel");
        if (antigo != null) {
            antigo.unregister();
        }
        if (!scoreboardAtivo) {
            return;
        }

        Objective obj = board.registerNewObjective("cv_panel", "dummy", scoreboardTitulo);
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        UUID uuid = player.getUniqueId();
        String classe = getClasse(uuid);
        int vidas = getVidas(uuid);
        String cor = getCorClasse(classe);
        String nomeClasse = getNomeClasse(classe);
        String objetivo = getObjetivoClasse(classe);

        List<String> linhas = new ArrayList<>();
        linhas.add(scoreboardSeparador);
        linhas.add(ChatColor.WHITE + "Classe: " + cor + ChatColor.BOLD + nomeClasse);
        if (CLASSE_PAGAO.equals(classe)) {
            linhas.add(ChatColor.WHITE + "Vidas: " + ChatColor.DARK_RED + "☠ Sem vidas");
        } else {
            linhas.add(ChatColor.WHITE + "Vidas: " + montarCoracoes(vidas, maxVidas) + ChatColor.GRAY + " (" + vidas + "/" + maxVidas + ")");
        }
        linhas.add(" ");
        linhas.add(ChatColor.YELLOW + "Objetivo:");
        linhas.add(cor + objetivo);
        linhas.add(scoreboardSeparador + ChatColor.RESET);

        Set<String> usados = new HashSet<>();
        int score = linhas.size();
        for (String linha : linhas) {
            String unica = linha;
            while (usados.contains(unica)) {
                unica = unica + ChatColor.RESET;
            }
            usados.add(unica);
            obj.getScore(unica).setScore(score--);
        }
    }

    private String montarCoracoes(int vidas, int max) {
        StringBuilder sb = new StringBuilder();
        int exibidos = Math.min(Math.max(max, vidas), 10);
        for (int i = 0; i < exibidos; i++) {
            sb.append(i < vidas ? ChatColor.RED + "❤" : ChatColor.DARK_GRAY + "❤");
        }
        return sb.toString();
    }

    private void atualizarTodosScoreboardsETimes() {
        for (Player online : Bukkit.getOnlinePlayers()) {
            aplicarIdentidadeVisual(online);
            atualizarScoreboardJogador(online);
        }
    }

    // --- Spawns ---
    private void salvarSpawn(String chave, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        String base = "spawns." + chave;
        spawnsConfig.set(base + ".world", loc.getWorld().getName());
        spawnsConfig.set(base + ".x", loc.getX());
        spawnsConfig.set(base + ".y", loc.getY());
        spawnsConfig.set(base + ".z", loc.getZ());
        spawnsConfig.set(base + ".yaw", (double) loc.getYaw());
        spawnsConfig.set(base + ".pitch", (double) loc.getPitch());
        salvarSpawns();
    }

    private Location carregarSpawn(String chave) {
        String base = "spawns." + chave;
        String worldName = spawnsConfig.getString(base + ".world");
        if (worldName == null) {
            return null;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }
        return new Location(
                world,
                spawnsConfig.getDouble(base + ".x"),
                spawnsConfig.getDouble(base + ".y"),
                spawnsConfig.getDouble(base + ".z"),
                (float) spawnsConfig.getDouble(base + ".yaw"),
                (float) spawnsConfig.getDouble(base + ".pitch")
        );
    }

    private Location gerarSpawnAleatorioPagao() {
        Location igreja = carregarSpawn(CLASSE_SOBREVIVENTE);
        World world = (igreja != null && igreja.getWorld() != null)
                ? igreja.getWorld()
                : (Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0));
        if (world == null) {
            return null;
        }

        double centerX = igreja != null ? igreja.getX() : world.getSpawnLocation().getX();
        double centerZ = igreja != null ? igreja.getZ() : world.getSpawnLocation().getZ();
        WorldBorder border = world.getWorldBorder();

        for (int tentativa = 0; tentativa < 40; tentativa++) {
            double angulo = RANDOM.nextDouble() * Math.PI * 2;
            double dist = raioExclusaoIgreja + RANDOM.nextDouble() * (raioMaximoPagao - raioExclusaoIgreja);
            int x = (int) Math.floor(centerX + Math.cos(angulo) * dist);
            int z = (int) Math.floor(centerZ + Math.sin(angulo) * dist);

            Location teste = new Location(world, x + 0.5, 64, z + 0.5);
            if (!border.isInside(teste)) {
                continue;
            }
            int y = world.getHighestBlockYAt(x, z);
            if (y <= world.getMinHeight() + 1) {
                continue;
            }
            Block chao = world.getBlockAt(x, y, z);
            Material tipo = chao.getType();
            if (!tipo.isSolid() || tipo == Material.LAVA || tipo == Material.WATER || tipo == Material.MAGMA_BLOCK || tipo == Material.CACTUS) {
                continue;
            }
            return new Location(world, x + 0.5, y + 1.0, z + 0.5, RANDOM.nextFloat() * 360f, 0f);
        }

        return carregarSpawn(CLASSE_PAGAO);
    }

    private Location obterSpawnParaClasse(String classe) {
        if (CLASSE_PAGAO.equals(classe)) {
            if (pagaoSpawnAleatorio) {
                Location aleatorio = gerarSpawnAleatorioPagao();
                if (aleatorio != null) {
                    return aleatorio;
                }
            }
            return carregarSpawn(CLASSE_PAGAO);
        }
        return carregarSpawn(CLASSE_SOBREVIVENTE);
    }

    private void transformarEmPagao(Player player) {
        setClasse(player.getUniqueId(), CLASSE_PAGAO, 0);
        String nomeExibido = getNomeExibido(player);

        player.sendMessage(msg("virou-pagao-chat"));
        player.sendTitle(msg("virou-pagao-titulo"), msg("virou-pagao-subtitulo"), 5, 60, 15);
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.7f, 0.8f);
        Bukkit.broadcastMessage(msg("virou-pagao-broadcast").replace("%jogador%", nomeExibido));

        atualizarTodosScoreboardsETimes();
    }

    private void transformarEmSobrevivente(Player player, int vidas) {
        int finalVidas = Math.max(1, Math.min(vidas, maxVidas));
        setClasse(player.getUniqueId(), CLASSE_SOBREVIVENTE, finalVidas);

        player.sendMessage(msg("virou-sobrevivente-chat")
                .replace("%vidas%", String.valueOf(finalVidas))
                .replace("%max%", String.valueOf(maxVidas)));
        player.sendTitle(msg("virou-sobrevivente-titulo"), msg("virou-sobrevivente-subtitulo"), 5, 60, 15);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);

        atualizarTodosScoreboardsETimes();
    }

    private UUID obterUuidPorNome(String alvoNome) {
        Player online = Bukkit.getPlayerExact(alvoNome);
        if (online != null) {
            return online.getUniqueId();
        }
        @SuppressWarnings("deprecation")
        OfflinePlayer offline = Bukkit.getOfflinePlayer(alvoNome);
        return offline.getUniqueId();
    }

    private String normalizarClasseArg(String raw) {
        if (raw == null) {
            return null;
        }
        String lower = raw.toLowerCase();
        if (lower.equals("sobrevivente") || lower.equals("fiel") || lower.equals("survivor")) {
            return CLASSE_SOBREVIVENTE;
        }
        if (lower.equals("pagao") || lower.equals("pagão") || lower.equals("corrompido")) {
            return CLASSE_PAGAO;
        }
        return null;
    }

    // --- Comandos ---
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase();

        if (cmd.equals("classesreload")) {
            if (!sender.hasPermission("classesvidas.admin")) {
                sender.sendMessage(ChatColor.RED + "Você não tem permissão para usar este comando.");
                return true;
            }
            carregarConfiguracoes();
            atualizarTodosScoreboardsETimes();
            sender.sendMessage(ChatColor.GREEN + "Configurações do ClassesVidas recarregadas!");
            return true;
        }

        if (cmd.equals("setspawnsobrevivente")) {
            if (!sender.hasPermission("classesvidas.admin")) {
                sender.sendMessage(ChatColor.RED + "Você não tem permissão para usar este comando.");
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Apenas jogadores podem definir o spawn.");
                return true;
            }
            salvarSpawn(CLASSE_SOBREVIVENTE, player.getLocation());
            player.sendMessage(msg("spawn-sobrevivente-salvo"));
            return true;
        }

        if (cmd.equals("setspawnpagao")) {
            if (!sender.hasPermission("classesvidas.admin")) {
                sender.sendMessage(ChatColor.RED + "Você não tem permissão para usar este comando.");
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Apenas jogadores podem definir o spawn.");
                return true;
            }
            salvarSpawn(CLASSE_PAGAO, player.getLocation());
            player.sendMessage(msg("spawn-pagao-salvo"));
            return true;
        }

        if (cmd.equals("classe")) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("ver")) {
                UUID alvoUuid;
                String alvoNome;
                if (args.length >= 2) {
                    alvoNome = args[1];
                    alvoUuid = obterUuidPorNome(alvoNome);
                } else if (sender instanceof Player p) {
                    alvoUuid = p.getUniqueId();
                    alvoNome = getNomeExibido(p);
                } else {
                    sender.sendMessage(ChatColor.RED + "Use: /classe ver <jogador>");
                    return true;
                }
                String c = getClasse(alvoUuid);
                int v = getVidas(alvoUuid);
                sender.sendMessage(ChatColor.YELLOW + alvoNome + ": " + getCorClasse(c) + getNomeClasse(c)
                        + (CLASSE_PAGAO.equals(c) ? "" : ChatColor.GRAY + " (" + v + "/" + maxVidas + " vidas)"));
                return true;
            }

            if (!sender.hasPermission("classesvidas.admin")) {
                sender.sendMessage(ChatColor.RED + "Apenas admins podem trocar classes.");
                return true;
            }
            if (args.length < 3 || !args[0].equalsIgnoreCase("set")) {
                sender.sendMessage(ChatColor.RED + "Use: /classe set <jogador> <sobrevivente|pagao> [vidas]");
                return true;
            }
            String alvoNome = args[1];
            String novaClasse = normalizarClasseArg(args[2]);
            if (novaClasse == null) {
                sender.sendMessage(ChatColor.RED + "Classe inválida! Use 'sobrevivente' ou 'pagao'.");
                return true;
            }
            int vidas = vidasIniciais;
            if (args.length >= 4 && CLASSE_SOBREVIVENTE.equals(novaClasse)) {
                try {
                    vidas = Math.max(1, Math.min(maxVidas, Integer.parseInt(args[3])));
                } catch (NumberFormatException e) {
                    sender.sendMessage(ChatColor.RED + "Quantidade de vidas inválida.");
                    return true;
                }
            }
            UUID alvoUuid = obterUuidPorNome(alvoNome);
            Player online = Bukkit.getPlayer(alvoUuid);
            if (CLASSE_PAGAO.equals(novaClasse)) {
                if (online != null) {
                    transformarEmPagao(online);
                } else {
                    setClasse(alvoUuid, CLASSE_PAGAO, 0);
                }
            } else {
                if (online != null) {
                    transformarEmSobrevivente(online, vidas);
                } else {
                    setClasse(alvoUuid, CLASSE_SOBREVIVENTE, vidas);
                }
            }
            sender.sendMessage(ChatColor.GREEN + "Classe de " + alvoNome + " alterada para "
                    + getCorClasse(novaClasse) + getNomeClasse(novaClasse) + ChatColor.GREEN + "!");
            return true;
        }

        if (cmd.equals("vida")) {
            if (args.length == 0 || args[0].equalsIgnoreCase("ver")) {
                UUID alvoUuid;
                String alvoNome;
                if (args.length >= 2) {
                    alvoNome = args[1];
                    alvoUuid = obterUuidPorNome(alvoNome);
                } else if (sender instanceof Player p) {
                    alvoUuid = p.getUniqueId();
                    alvoNome = getNomeExibido(p);
                } else {
                    sender.sendMessage(ChatColor.RED + "Use: /vida ver <jogador>");
                    return true;
                }
                String c = getClasse(alvoUuid);
                int v = getVidas(alvoUuid);
                sender.sendMessage(ChatColor.YELLOW + "Vidas de " + alvoNome + ": "
                        + (CLASSE_PAGAO.equals(c) ? ChatColor.DARK_RED + "Pagão (0)" : ChatColor.RED + "" + v + "/" + maxVidas));
                return true;
            }

            if (!sender.hasPermission("classesvidas.admin")) {
                sender.sendMessage(ChatColor.RED + "Apenas admins podem adicionar/remover vidas. Use /darvida <jogador> para doar uma das suas.");
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage(ChatColor.RED + "Use: /vida <add|remove|set> <jogador> <quantidade>");
                return true;
            }
            String acao = args[0].toLowerCase();
            String alvoNome = args[1];
            int qtd;
            try {
                qtd = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                sender.sendMessage(ChatColor.RED + "Quantidade inválida.");
                return true;
            }
            if (qtd < 0) {
                sender.sendMessage(ChatColor.RED + "Use um número positivo.");
                return true;
            }
            UUID alvoUuid = obterUuidPorNome(alvoNome);
            Player online = Bukkit.getPlayer(alvoUuid);
            int atual = getVidas(alvoUuid);
            int novo = atual;

            if (acao.equals("add")) {
                novo = Math.min(maxVidas, atual + qtd);
                if (CLASSE_PAGAO.equals(getClasse(alvoUuid)) && novo > 0) {
                    setClasse(alvoUuid, CLASSE_SOBREVIVENTE, novo);
                } else {
                    setVidas(alvoUuid, novo);
                }
            } else if (acao.equals("remove")) {
                novo = Math.max(0, atual - qtd);
                if (novo == 0) {
                    if (online != null) {
                        transformarEmPagao(online);
                    } else {
                        setClasse(alvoUuid, CLASSE_PAGAO, 0);
                    }
                } else {
                    setVidas(alvoUuid, novo);
                }
            } else if (acao.equals("set")) {
                novo = Math.min(maxVidas, Math.max(0, qtd));
                if (novo == 0) {
                    if (online != null) {
                        transformarEmPagao(online);
                    } else {
                        setClasse(alvoUuid, CLASSE_PAGAO, 0);
                    }
                } else {
                    setClasse(alvoUuid, CLASSE_SOBREVIVENTE, novo);
                }
            } else {
                sender.sendMessage(ChatColor.RED + "Use: /vida <add|remove|set|ver> <jogador> <quantidade>");
                return true;
            }

            if (online != null) {
                atualizarTodosScoreboardsETimes();
            }
            sender.sendMessage(ChatColor.GREEN + "Vidas de " + alvoNome + " atualizadas para " + novo + "/" + maxVidas + ".");
            return true;
        }

        if (cmd.equals("nick")) {
            boolean admin = sender.hasPermission("classesvidas.admin");
            if (!nickPermitirJogadores && !admin) {
                sender.sendMessage(msg("nick-sem-permissao"));
                return true;
            }
            if (args.length == 0) {
                sender.sendMessage(ChatColor.RED + "Use: /nick <NovoNick|reset>" + (admin ? " ou /nick <jogador> <NovoNick|reset>" : ""));
                return true;
            }

            Player alvo;
            String novoNick;
            boolean outroJogador = false;
            if (args.length >= 2 && admin && Bukkit.getPlayerExact(args[0]) != null) {
                alvo = Bukkit.getPlayerExact(args[0]);
                novoNick = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
                outroJogador = !(sender instanceof Player p) || !p.getUniqueId().equals(alvo.getUniqueId());
            } else {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(ChatColor.RED + "Use: /nick <jogador> <NovoNick|reset>");
                    return true;
                }
                alvo = p;
                novoNick = String.join(" ", args).trim();
            }

            UUID alvoUuid = alvo.getUniqueId();
            String cor = getCorClasse(getClasse(alvoUuid));
            if (novoNick.equalsIgnoreCase("reset")) {
                dadosConfig.set("jogadores." + alvoUuid.toString() + ".nick", null);
                salvarDados();
                alvo.setDisplayName(cor + alvo.getName() + ChatColor.RESET);
                aplicarIdentidadeVisual(alvo);
                atualizarTodosScoreboardsETimes();
                if (outroJogador) {
                    sender.sendMessage(msg("nick-resetado-outro").replace("%alvo%", alvo.getName()));
                }
                alvo.sendMessage(msg("nick-resetado").replace("%nick%", alvo.getName()));
                return true;
            }

            if (novoNick.length() < nickMinimo || novoNick.length() > nickMaximo) {
                sender.sendMessage(msg("tamanho-invalido")
                        .replace("%min%", String.valueOf(nickMinimo))
                        .replace("%max%", String.valueOf(nickMaximo)));
                return true;
            }
            if (!regexPermitido.matcher(novoNick).matches()) {
                sender.sendMessage(msg("caracteres-invalidos"));
                return true;
            }

            dadosConfig.set("jogadores." + alvoUuid.toString() + ".nick", novoNick);
            salvarDados();
            aplicarIdentidadeVisual(alvo);
            atualizarTodosScoreboardsETimes();

            if (outroJogador) {
                sender.sendMessage(msg("nick-alterado-outro")
                        .replace("%alvo%", alvo.getName())
                        .replace("%cor%", cor)
                        .replace("%nick%", novoNick));
            }
            alvo.sendMessage(msg("nick-alterado")
                    .replace("%cor%", cor)
                    .replace("%nick%", novoNick));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando só pode ser usado por jogadores.");
            return true;
        }

        UUID uuid = player.getUniqueId();

        if (cmd.equals("darvida")) {
            if (!permitirDoarVida) {
                player.sendMessage(msg("doar-desativado"));
                return true;
            }
            if (args.length < 1) {
                player.sendMessage(ChatColor.RED + "Use: /darvida <jogador>");
                return true;
            }
            if (!CLASSE_SOBREVIVENTE.equals(getClasse(uuid))) {
                player.sendMessage(msg("doar-apenas-sobrevivente"));
                return true;
            }
            int minhasVidas = getVidas(uuid);
            if (minhasVidas <= 1) {
                player.sendMessage(msg("doar-sem-vidas-sobrando"));
                return true;
            }
            Player alvo = Bukkit.getPlayerExact(args[0]);
            if (alvo == null) {
                player.sendMessage(ChatColor.RED + "Jogador não encontrado ou offline.");
                return true;
            }
            if (alvo.getUniqueId().equals(uuid)) {
                player.sendMessage(msg("doar-si-mesmo"));
                return true;
            }
            if (!CLASSE_SOBREVIVENTE.equals(getClasse(alvo.getUniqueId()))) {
                player.sendMessage(msg("doar-alvo-pagao"));
                return true;
            }
            int vidasAlvo = getVidas(alvo.getUniqueId());
            if (vidasAlvo >= maxVidas) {
                player.sendMessage(msg("doar-alvo-cheio")
                        .replace("%alvo%", getNomeExibido(alvo))
                        .replace("%max%", String.valueOf(maxVidas)));
                return true;
            }

            int novasMinhas = minhasVidas - 1;
            int novasAlvo = vidasAlvo + 1;
            setVidas(uuid, novasMinhas);
            setVidas(alvo.getUniqueId(), novasAlvo);
            atualizarTodosScoreboardsETimes();

            player.sendMessage(msg("doar-sucesso-remetente")
                    .replace("%alvo%", getNomeExibido(alvo))
                    .replace("%vidas%", String.valueOf(novasMinhas))
                    .replace("%max%", String.valueOf(maxVidas)));
            alvo.sendMessage(msg("doar-sucesso-destinatario")
                    .replace("%doador%", getNomeExibido(player))
                    .replace("%vidas%", String.valueOf(novasAlvo))
                    .replace("%max%", String.valueOf(maxVidas)));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.0f);
            alvo.playSound(alvo.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
            return true;
        }

        if (cmd.equals("spawn")) {
            if (!permitirComandoSpawn) {
                player.sendMessage(msg("spawn-comando-desativado"));
                return true;
            }
            String classe = getClasse(uuid);
            Location destino = obterSpawnParaClasse(classe);
            if (destino == null) {
                player.sendMessage(msg("spawn-nao-configurado"));
                return true;
            }
            player.teleport(destino);
            player.sendMessage(msg("spawn-teleporte")
                    .replace("%cor%", getCorClasse(classe))
                    .replace("%classe%", getNomeClasse(classe)));
            return true;
        }

        return false;
    }

    // --- Eventos ---
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Atrasa 10 ticks para rodar depois de plugins de nome permanente (ex: NomePermanente em 5 ticks)
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) {
                garantirDadosJogador(player.getUniqueId());
                atualizarTodosScoreboardsETimes();
            }
        }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        scoreboards.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        UUID uuid = player.getUniqueId();
        if (!CLASSE_SOBREVIVENTE.equals(getClasse(uuid))) {
            return;
        }
        int novasVidas = Math.max(0, getVidas(uuid) - 1);
        setVidas(uuid, novasVidas);

        if (novasVidas <= 0) {
            transformarEmPagao(player);
        } else {
            player.sendMessage(msg("perdeu-vida")
                    .replace("%vidas%", String.valueOf(novasVidas))
                    .replace("%max%", String.valueOf(maxVidas)));
            atualizarTodosScoreboardsETimes();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        String classe = getClasse(player.getUniqueId());
        Location destino = obterSpawnParaClasse(classe);
        if (destino != null) {
            event.setRespawnLocation(destino);
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline()) {
                atualizarTodosScoreboardsETimes();
            }
        }, 5L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String classe = getClasse(player.getUniqueId());
        String cor = getCorClasse(classe);
        String exibido = getNomeExibido(player);
        event.setFormat(cor + exibido + ChatColor.RESET + ": " + ChatColor.WHITE + "%2$s");
    }
}
