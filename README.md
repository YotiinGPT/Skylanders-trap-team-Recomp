<div align="center">

<img src="tools/skylands-private/android/res/mipmap-xxxhdpi/ic_launcher.webp" width="132" alt="Skylands">

# Skylands

**Skylanders: Trap Team — Xbox 360 → Android ARM64**

Recompilação estática para Android com ReXGlue e Vulkan.

[![Android](https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Arquitetura](https://img.shields.io/badge/ARM64-aarch64-blue)](https://github.com/tsapZ/rexglue-sdk)
[![Vulkan](https://img.shields.io/badge/Renderizador-Xenos%20%2F%20Vulkan-red)](https://www.vulkan.org/)
[![Runtime CI](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/actions/workflows/skylands-xbox360-runtime.yml/badge.svg?branch=skylands-xbox360-probe)](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/actions/workflows/skylands-xbox360-runtime.yml)
[![Interface CI](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/actions/workflows/skylands-android-shell.yml/badge.svg?branch=skylands-xbox360-probe)](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/actions/workflows/skylands-android-shell.yml)

**Alpha experimental · Projeto independente e não oficial**

[Recursos](#recursos) · [Compatibilidade](#compatibilidade) · [Desenvolvimento](#desenvolvimento) · [Créditos](CREDITS.md)

</div>

## Sobre

Skylands é um projeto de preservação e recompilação estática dedicado à franquia Skylanders. O primeiro alvo é **Skylanders: Trap Team de Xbox 360**, com o código PowerPC traduzido para ARM64, serviços do console adaptados pelo ReXGlue e processamento gráfico Xenos sobre Vulkan. Não é um emulador genérico de Xbox 360: a recompilação é específica para o executável do jogo.

O objetivo é jogar no Android sem depender de PC durante a execução, com leitura direta de uma ISO própria, portal virtual, controle físico e touchscreen. A prioridade inicial é estabilidade a 30 FPS e redução de engasgos; 40 e 60 FPS são metas futuras, não resultados medidos.

> **Status em 8 de dezembro de 2026:** a v0.2 privada chegou à tela inicial “Press A to begin” no POCO F7, com o logotipo escuro. A v0.3 privada foi empacotada e assinada após a compilação bem-sucedida da interface e do runtime com AdrenoTools. Touchscreen, drivers personalizados, gameplay e estabilidade ainda precisam de teste no aparelho.

## Skylanders: Trap Team — Xbox 360

<div align="center">
<img src="https://images.launchbox-app.com/1c65fa7f-4d40-4051-9056-23c3e8d9f98b.png" width="180" alt="Capa norte-americana Xbox 360 de Skylanders: Trap Team">
<p><em>Capa da edição Xbox 360 (2014)</em></p>
</div>

| | |
|---|---|
| <img src="https://images.launchbox-app.com/7404f590-9a77-4b48-92c8-1a605a62a3ee.jpg" width="420" alt="Trap Team: cenário tropical"> | <img src="https://images.launchbox-app.com/85075148-70aa-4f72-ad53-431662a3721f.jpg" width="420" alt="Trap Team: criatura colorida"> |
| <img src="https://images.launchbox-app.com/a17d5f4c-d84b-4f9c-b9e0-5bc9db642fe6.jpg" width="420" alt="Trap Team: Snap Shot"> | **Sobre o jogo**<br>Trap Team é a quarta aventura principal da franquia. Capture vilões, alterne entre heróis e vilões e explore Skylands. O lançamento original é de 2014. |

*Imagens de referência da [ficha Xbox 360 no LaunchBox Games Database](https://gamesdb.launchbox-app.com/games/details/22652), não capturas produzidas pelo Skylands. A ficha identifica a plataforma; o hardware de captura de cada screenshot não foi confirmado independentemente. Arte e marcas pertencem aos respectivos titulares.*

## Recursos

| Recurso | Estado |
|---|---|
| Recompilação PowerPC → ARM64 | Inicialização observada na v0.2 |
| Montagem XDVDFS da ISO em somente leitura | Inicialização pela ISO observada |
| Renderização Xenos/Vulkan | Tela inicial observada; defeito no logotipo |
| Portal de software e arquivos de figuras do usuário | Integrado; uso em gameplay a validar |
| Touchscreen, multitouch, dois analógicos e botões Xbox | Compilado e empacotado na v0.3; teste pendente |
| Controles físicos pelo SDL3 | Infraestrutura integrada; teste pendente |
| Importador de driver ZIP (AdrenoTools) | Compilado e empacotado na v0.3; teste pendente |
| Cache separado por driver | Caminhos implementados; comportamento a validar |
| Pré-compilação de shaders / 40–60 FPS | Planejado |
| Campanha, cooperação e compatibilidade integral | Ainda não comprovadas |

## Compatibilidade

- Origem: **Xbox 360**, Title ID `41560911`. Discos PAL e LATAM específicos são reconhecidos pelos hashes e código pinados; outros discos precisam de análise.
- Destino: Android 9+ (API 28), ARM64, Vulkan. É o alvo de compilação, não garantia de compatibilidade com todo aparelho.
- Primeiro aparelho de teste: POCO F7, Snapdragon 8s Gen 4 e Adreno 825.
- Drivers do sistema são a referência. Drivers personalizados são opcionais e experimentais; importe apenas ZIPs confiáveis e compatíveis.
- É necessário possuir uma cópia legítima do jogo. A ISO permanece no armazenamento original; apenas o XEX (aprox. 9 MB) é copiado automaticamente para cache privado de verificação. Os demais recursos são lidos pelo dispositivo virtual. Alguns acessos auxiliares do portal ainda precisam de testes.

## Utilização da alpha privada

1. Instale uma build privada assinada com a chave do proprietário.
2. Abra Skylands, selecione a ISO original de Xbox 360 e aguarde a verificação.
3. Na v0.3, escolha o driver Vulkan do sistema ou importe um ZIP confiável antes de iniciar.
4. Inicie o jogo. O overlay TOUCH da v0.3 permite mostrar ou esconder os botões virtuais.
5. Em caso de erro, volte ao launcher e selecione o driver do sistema. Registre o log para diagnóstico.

O repositório público disponibiliza **código de integração, testes e componentes públicos**, não um APK jogável contendo o executável recompilado do jogo. Os artefatos de CI não devem ser confundidos com a alpha privada.

## Desenvolvimento

```text
tools/
  skylands-private/         Launcher, ISO/SAF, controles, drivers e build privada
  skylands-xbox360/         Adaptações do ReXGlue, portal e runtime Vulkan
android-xbox360-probe/      Diagnóstico inicial do portal (não é o jogo)
docs/                      Notas técnicas da integração Xbox 360
.github/workflows/         CI de código público, testes e exportação do runtime
```

Ferramentas: NDK r28c (`28.2.13676358`), SDK/API 35 e build-tools 35, JDK, CMake, Ninja e Python. Os scripts fixam revisões de dependências e verificam arquitetura, alinhamento ELF de 16 KiB e dependências.

```sh
git clone --branch skylands-xbox360-probe https://github.com/YotiinGPT/Skylanders-trap-team-Recomp.git
cd Skylanders-trap-team-Recomp
bash tools/skylands-xbox360/audit_android_patches.sh
python3 -m unittest discover -s tools/skylands-private -p 'test_*.py' -v
```

Leia o [handoff técnico](docs/SKYLANDS_HANDOFF.md) antes de tentar uma compilação privada. Ele contém registros históricos e etapas sucessivas; as observações iniciais não representam o estado atual. A preparação do título necessita de executável próprio e workspace fora do Git. Não publique arquivos originais, código gerado a partir do jogo, objetos, APKs privados, chaves de assinatura, dumps de figuras ou saves.

- [Leitura direta da ISO](docs/SKYLANDS_DIRECT_ISO.md)
- [Touchscreen e controles](docs/SKYLANDS_TOUCH_AND_DRIVER.md)
- [Drivers Vulkan personalizados](docs/SKYLANDS_CUSTOM_VULKAN.md)
- [Integração Xbox 360](docs/skylands-xbox360-integration.md)
- [GitHub Actions](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/actions)

## Próximos passos

- Testar driver do sistema e drivers alternativos, propriedades Vulkan e correção do logotipo escuro.
- Validar touchscreen, portal de software, primeira fase, saves e frametime.
- Investigar cache de shaders e otimizações térmicas para 30 FPS estáveis.
- Avaliar outros títulos da franquia depois de estabilizar o Trap Team.

## Créditos e licença

Desenvolvimento da integração Android: **YotiinGPT / Skylands**, com assistência de ferramentas de IA. O projeto utiliza TrapTeamRecomp, ReXGlue, Xenia, skylanders-portal, SDL3, adaptações Android de RaymanOriginsRecomp e libadrenotools. Agradecimentos completos, revisões fixadas e licenças estão em [CREDITS.md](CREDITS.md).

Skylands é um projeto de fãs, sem afiliação ou endosso da Activision, Microsoft ou dos desenvolvedores originais. Skylanders e Xbox pertencem aos respectivos titulares. O código upstream mantém sua licença; o arquivo [LICENSE](LICENSE) preserva a licença MPL-2.0 herdada do repositório, e scripts identificados por SPDX mantêm as licenças declaradas. A referência GPL-3.0 e suas obrigações precisam ser respeitadas em qualquer distribuição aplicável.

O histórico da base Android original está preservado na branch [android](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/tree/android). A pesquisa Wii U está preservada em [skylands-trap-team](https://github.com/YotiinGPT/Skylanders-trap-team-Recomp/tree/skylands-trap-team). Nenhuma dessas branches foi alterada por esta reorganização.
