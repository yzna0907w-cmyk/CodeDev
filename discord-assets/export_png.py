from pathlib import Path
import cairosvg

source = Path(__file__).resolve().parent
output = source.parent / "build" / "discord-assets"
output.mkdir(parents=True, exist_ok=True)

for svg in sorted(source.glob("*.svg")):
    png = output / f"{svg.stem}.png"
    cairosvg.svg2png(
        url=str(svg),
        write_to=str(png),
        output_width=1024,
        output_height=1024,
    )
    print(f"Exported {png.name}")
