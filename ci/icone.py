"""
Génère l'icône de l'application « Ombre longue » (choisie par Mathieu le 2026-12-11) : cavalier
géométrique crème, crinière et œil en creux, ombre plate à 45° vert sombre, sur le vert d'accent.

Produit, pour chaque densité, les trois calques de l'icône adaptative (res/mipmap-*/ic_launcher_*.png),
ainsi que l'image de référence docs/design/icones/icone-ombre-longue.png et son SVG. Le rendu passe par
Edge sans fenêtre (headless), sous Windows ; à relancer à la main seulement : python ci/icone.py
"""
import os
import subprocess
import tempfile

kRoot = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
kEdge = r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'

# Couleurs (design system : accent, accent assombri, surface claire).
kGreen = '#1F6F5C'
kShadow = '#16574A'
kCream = '#F4F2EE'

# Cavalier en buste, regard à gauche, dans un repère 0..100.
kKnight = (
	'M33 90 L35 76 C37 68.5 41.5 63 48.5 58.5 L39 62 L23 64.5 Q16 64.5 15 58.5 L14.8 52 '
	'L27 36.5 L32.5 24 L37 11 L44.5 20 C64 19.5 79.5 34 81.5 57 L83 90 Z'
)
kEye = 'M28.5 39.5 L35 36.5 L35.8 41.8 Z'
kMane = 'M46.5 26.5 C60.5 27.5 70.5 39 72.5 56 L73.5 82'

# Cavalier centré dans le carré visible de l'icône (repère 0..100 = zone visible de 72 dp).
kPlace = 'translate(50 50) scale(0.66) translate(-49 -51)'

# Ombre : copies du cavalier décalées à 45°, jusqu'au bord du calque de 108 dp.
kShadowStep = 0.25
kShadowCount = 440

# Calque de 108 dp autour de la zone visible de 72 dp : de -25 à 125 dans le repère 0..100.
kLayerBox = '-25 -25 150 150'

# Densités Android : taille du calque en pixels.
kDensities = {'mdpi': 108, 'hdpi': 162, 'xhdpi': 216, 'xxhdpi': 324, 'xxxhdpi': 432}


def shadow():
	"""Ombre longue : copies du cavalier décalées à 45°."""
	vCopies = ''.join(f'<path transform="translate({i * kShadowStep} {i * kShadowStep})" d="{kKnight}"/>' for i in range(1, kShadowCount))
	return f'<g transform="{kPlace}" fill="{kShadow}">{vCopies}</g>'


def knight(inCut):
	"""Cavalier crème, œil et crinière dans la couleur [inCut]."""
	return (
		f'<g transform="{kPlace}"><path d="{kKnight}" fill="{kCream}"/><path d="{kEye}" fill="{inCut}"/>'
		f'<path d="{kMane}" fill="none" stroke="{inCut}" stroke-width="2.6"/></g>'
	)


def monochrome():
	"""Silhouette blanche, œil et crinière évidés (icônes à thème d'Android)."""
	return (
		'<defs><mask id="trous"><rect x="-25" y="-25" width="150" height="150" fill="white"/>'
		f'<g transform="{kPlace}"><path d="{kEye}" fill="black"/><path d="{kMane}" fill="none" stroke="black" stroke-width="2.6"/></g></mask></defs>'
		f'<g mask="url(#trous)"><g transform="{kPlace}"><path d="{kKnight}" fill="white"/></g></g>'
	)


def svg(inBody, inSize, inBox=kLayerBox):
	"""Document SVG carré de [inSize] pixels."""
	return f'<svg xmlns="http://www.w3.org/2000/svg" width="{inSize}" height="{inSize}" viewBox="{inBox}">{inBody}</svg>'


def render(inSvg, inSize, inPath):
	"""Rend un SVG en PNG transparent avec Edge sans fenêtre."""
	with tempfile.TemporaryDirectory() as vDir:
		vHtml = os.path.join(vDir, 'icone.html')
		with open(vHtml, 'w', encoding='utf-8') as vFile:
			vFile.write(f'<html><body style="margin:0;background:transparent">{inSvg}</body></html>')
		subprocess.run(
			[
				kEdge, '--headless=new', '--disable-gpu', '--hide-scrollbars', '--default-background-color=00000000',
				f'--screenshot={inPath}', f'--window-size={inSize},{inSize}', 'file:///' + vHtml.replace(os.sep, '/'),
			],
			check=True,
			capture_output=True,
		)


def main():
	"""Calques de chaque densité, puis image et SVG de référence."""
	vLayers = {
		'background': f'<rect x="-25" y="-25" width="150" height="150" fill="{kGreen}"/>',
		'foreground': shadow() + knight(kGreen),
		'monochrome': monochrome(),
	}
	for vDensity, vSize in kDensities.items():
		for vName, vBody in vLayers.items():
			vPath = os.path.join(kRoot, 'app', 'src', 'main', 'res', f'mipmap-{vDensity}', f'ic_launcher_{vName}.png')
			render(svg(vBody, vSize), vSize, vPath)
			print(vPath)
	# Référence : zone visible seule, 1024 px.
	vReference = svg(f'<rect width="100" height="100" fill="{kGreen}"/>' + shadow() + knight(kGreen), 1024, '0 0 100 100')
	vDocs = os.path.join(kRoot, 'docs', 'design', 'icones')
	with open(os.path.join(vDocs, 'icone-ombre-longue.svg'), 'w', encoding='utf-8') as vFile:
		vFile.write(vReference)
	render(vReference, 1024, os.path.join(vDocs, 'icone-ombre-longue.png'))
	print('icone-ombre-longue.png')


if __name__ == '__main__':
	main()
