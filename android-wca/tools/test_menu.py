import pathlib
import re
import unittest

BASE = pathlib.Path(__file__).resolve().parents[2] / 'android-wca/app/src/main'
class MenuTest(unittest.TestCase):
    def test_menu_visual_and_actions(self):
        html=(BASE/'assets/menu-wca.html').read_text()
        m=(BASE/'java/com/wca/independente/MainActivity.kt').read_text()
        bridge=(BASE/'java/com/wca/independente/MenuWca.kt').read_text()
        botao=(BASE/'java/com/wca/independente/BotaoMenu.kt').read_text()
        actions=set(re.findall(r'data-action="([a-z]+)"',html))
        self.assertEqual(actions, {'support','settings','verify','review','update','reinstall','toggle','restart','premium','close'})
        for act in actions - {'close'}: self.assertIn('"'+act+'" to', m)
        for token in ('@keyframes girar', '@keyframes entrar', '<svg', 'data-action="toggle"', 'Habilitar WCA', 'Desabilitar WCA', 'data-action="close"'):
            self.assertIn(token, html)
        for token in ('!acoes.containsKey(id)', 'settings.blockNetworkLoads = true', 'setCanceledOnTouchOutside(true)', 'if (id == "close") dialog.dismiss() else acoes[id]?.invoke()'):
            self.assertIn(token, bridge)
        for token in ('Choreographer.FrameCallback', '.08f', '2_500_000_000L', 'onDetachedFromWindow', 'removeFrameCallback', 'setShadowLayer'):
            self.assertIn(token, botao)
        self.assertIn('https://t.me/Andredye',m)
        self.assertIn('https://wa.me/5581997573129',m)
        self.assertNotIn('Tasker/Projeto',html)

if __name__ == '__main__': unittest.main()
