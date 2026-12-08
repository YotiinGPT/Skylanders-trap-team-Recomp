# ISO direta no Skylands (Xbox 360)

Objetivo: selecionar a ISO local uma vez, montar como disco somente leitura e acessar os arquivos durante a execução. Não copiar a ISO nem extrair todos os recursos.

## Implementado nesta etapa
- ACTION_OPEN_DOCUMENT e permissão persistente de leitura (SAF).
- Leitor Java XDVDFS por FileChannel, offsets de 64 bits, validação de limites, proteção contra ciclos nas árvores consultadas, SHA-256 do XEX PAL/LATAM já fixado e presença de level/title.arc.
- Testes sintéticos de leituras além de 4 GiB, hash, árvore cíclica, extensão fora do arquivo e cabeçalho truncado. O APK shell só será produzido se os testes passarem.
- A ISO não é modificada. Não há cópia integral nem extração.
- Iniciar pela ISO permanece desativado: a validação não significa que o runtime já pode montar a imagem. O fluxo opcional de pasta extraída permanece intacto.

## Integração restante
O SDK fixado possui DiscImageDevice (mapeia XDVDFS somente leitura), mas Runtime::SetupVfs sempre monta HostPathDevice; ReXApp exige diretório e verifica o XEX por caminho host; o título também valida XEX pelo filesystem host. Além disso, Alchemy, música, fontes/retratos e alguns módulos do portal leem arquivos do disco por APIs host. A montagem precisa adaptar esses caminhos, não somente trocar o argumento.

- Reabrir a URI SAF no processo :game, manter o descritor vivo e usar acesso de leitura aleatória (não converter URI content:// em caminho inventado).
- Validar todos os limites/ciclos do parser nativo antes de mapear imagem não confiável, e testar arquivos grandes e offsets de 64 bits.
- Montar DiscImageDevice em game:/d: e validar o XEX pelo conteúdo do dispositivo. Usar VFS também nos acessos host específicos ou um cache sob demanda apenas dos recursos realmente requeridos; nunca extrair a ISO inteira.
- Salvar configurações, saves, figuras e shaders separadamente, fora da ISO.
- Testar montagem e leituras em Android, depois inicialização e gameplay real. Não publicar uma build como jogável até confirmar.
