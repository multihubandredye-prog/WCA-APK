import pathlib
import re
import shutil
import subprocess
import tempfile
import unittest

BASE = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'
KT = BASE / 'java/com/wca/independente'

class NomeSessaoTest(unittest.TestCase):
    def test_so_primeira_instalacao_e_com_verificacoes(self):
        api = (KT / 'ApiLocal.kt').read_text()
        conexoes = (KT / 'Conexoes.kt').read_text()
        tela = (KT / 'MainActivity.kt').read_text()
        section = api.split('fun configurarNomePrimeiraSessao', 1)[1].split('fun reiniciar(', 1)[0]
        for token in ('NOME_SESSAO_PADRAO', 'nomeSessaoValido', 'RegistroDispositivos.temRegistros(context)', 'listaDispositivos(requisicao(context, "GET", "/devices"))',
                      'check(anteriores.length() == 0)', 'check(matches.size <= 1)', 'check(file.readText() == original)',
                      'android.util.AtomicFile', 'reiniciar(context, report)', 'status.startsWith("API ONLINE")'):
            self.assertIn(token,section)
        self.assertIn('const val NOME_SESSAO_PADRAO = "WhatsConnectApi - Tasker"',api)
        create = conexoes.split('fun iniciarPrimeiraConexao',1)[1].split('private fun confirmarCriacao',1)[0]
        self.assertLess(create.index('configurarNomePrimeiraSessao'), create.index('"POST", "/devices"'))
        self.assertGreater(create.rindex('ApiLocal.listaDispositivos('),create.index('configurarNomePrimeiraSessao'))
        self.assertIn('NOME DA SESSÃO (OPCIONAL)',tela)
        self.assertIn('if (available && phoneValid) View.VISIBLE',tela)
        self.assertIn('clipChildren = false; clipToPadding = false',tela)
        self.assertIn('topMargin = (12*headerDensity).toInt()',tela)

    @unittest.skipUnless(shutil.which('javac') and shutil.which('java'), 'JDK não disponível')
    def test_regex_da_linha_app_os_na_jvm_preserva_restante_do_env(self):
        source=(KT/'ApiLocal.kt').read_text()
        literal = re.search(r'val pattern = Regex\(("(?:[^"\\]|\\.)*")\)', source[source.index('fun configurarNomePrimeiraSessao'):]).group(1)
        code = '''import java.util.regex.*;
public class TestEnv {
 public static void main(String[] args) {
   Pattern p=Pattern.compile(PATTERN);
   String before="# segredo\\r\\n  APP_OS=\\\"antigo\\\"\\r\\nAPP_PORT=3000\\r\\nAUDIO=x\\r\\n";
   Matcher m=p.matcher(before); int n=0; while(m.find()) n++; if(n!=1)throw new Error("contagem " + n);
   String after=p.matcher(before).replaceFirst(Matcher.quoteReplacement("APP_OS=\\\"Meu WhatsApp\\\""));
   String expected="# segredo\\r\\nAPP_OS=\\\"Meu WhatsApp\\\"\\r\\nAPP_PORT=3000\\r\\nAUDIO=x\\r\\n";
   if(!after.equals(expected))throw new Error(after);
   if(p.matcher("APP_OSTRA=xx\\n").find())throw new Error("chave errada");
   Matcher duplicate=p.matcher("APP_OS=a\\nAPP_OS=b\\n"); n=0;while(duplicate.find())n++;if(n!=2)throw new Error("duplicada");
 }
}'''.replace('PATTERN',literal)
        with tempfile.TemporaryDirectory() as td:
            path=pathlib.Path(td)/'TestEnv.java';path.write_text(code)
            subprocess.run(['javac', str(path)],check=True,capture_output=True)
            subprocess.run(['java','-cp',td,'TestEnv'],check=True,capture_output=True)

if __name__ == '__main__': unittest.main()
