package com.wca.independente

/** Borda e entrada aplicadas ao quadro HTML real, após o carregamento da página. */
object MolduraDialogo {
    private val estilo = "<sty" + "le>" + """
@keyframes wcaEntrada{from{opacity:0;transform:scale(.55)}to{opacity:1;transform:none}}
@keyframes wcaBorda{to{background-position:240% 240%}}
@keyframes wcaBordaDupla{to{background-position:0 0,240% 240%}}
@keyframes wcaSaida{to{opacity:0;transform:scale(.55)}}
body>.border,body>.frame{background:linear-gradient(115deg,#11a5c0,#b5fb2a,#e0bf4d,#11a5c0)!important;background-size:240% 240%!important;animation:wcaBorda 6s linear infinite!important}
body>.border:before{display:none!important}
body>.border,body>.frame,body>.card{opacity:0;transform:scale(.55);transform-origin:center center}
body>.card,.overlay>.confirm,.overlay>.selected,.confirm>div{border:.277778rem solid transparent!important;background:linear-gradient(#0a1822,#0a1822) padding-box,linear-gradient(115deg,#11a5c0,#b5fb2a,#e0bf4d,#11a5c0) border-box!important;background-size:100% 100%,240% 240%!important;animation:wcaEntrada .48s ease-out both,wcaBordaDupla 6s linear infinite!important}
body>.card{animation:wcaBordaDupla 6s linear infinite!important}
.overlay>.confirm.wca-saindo,.overlay>.selected.wca-saindo,.confirm>div.wca-saindo{animation:wcaSaida .32s ease-in both!important;pointer-events:none!important}
.overlay[data-aberta]>.confirm,.overlay[data-aberta]>.selected{animation:wcaEntrada .32s ease-out both!important}
""" + "</sty" + "le>"
    private val entrada = "<scr" + "ipt>" + """
document.addEventListener('DOMContentLoaded',function(){
 const caixa=document.querySelector('body > .border,body > .frame,body > .card');if(!caixa)return;if(!window.wcaAnimacoes){caixa.style.opacity='1';caixa.style.transform='none';return;}
 caixa.style.opacity='0';caixa.style.transform='scale(.55)';
 requestAnimationFrame(()=>requestAnimationFrame(()=>{let inicio=null;
 function quadro(agora){if(inicio===null)inicio=agora;let t=Math.min(1,(agora-inicio)/480),ease=1-Math.pow(1-t,3);
 caixa.style.opacity=String(ease);caixa.style.transform='scale('+(0.55+0.45*ease)+')';
 if(t<1)requestAnimationFrame(quadro);else{caixa.style.opacity='1';caixa.style.transform='none'}}
 requestAnimationFrame(quadro)}));
});
""" + "</scr" + "ipt>"
    fun aplicar(html: String, context: android.content.Context): String {
        val habilitado = IdiomaWca.animacoes(context)
        val flag = "<scr" + "ipt>window.wcaAnimacoes=" + habilitado + ";window.wcaDuracao=" + (if (habilitado) "320" else "0") + ";</scr" + "ipt>"
        // Desliga somente entrada/saída, não a animação contínua da borda.
        val semMovimento = if (habilitado) "" else "<sty" + "le>.overlay>.confirm,.overlay>.selected,.confirm>div{animation:wcaBordaDupla 6s linear infinite!important}.overlay>.confirm.wca-saindo,.overlay>.selected.wca-saindo,.confirm>div.wca-saindo{animation:none!important}</sty" + "le>"
        return IdiomaWca.html(context, html.replace("</head>", estilo + semMovimento + flag + entrada + "</head>", ignoreCase = true))
    }
}
