#!/usr/bin/env python3
"""Script para generar iconos de app a partir de la imagen del logo"""

try:
    from PIL import Image
    import os

    # Ruta de la imagen original
    source_image = r"C:\Users\Joguca\AndroidStudioProjects\Radio2\app\src\main\res\drawable\radio_joselines.png"
    base_path = r"C:\Users\Joguca\AndroidStudioProjects\Radio2\app\src\main\res"

    # Configuración de iconos para cada densidad
    sizes = {
        'mipmap-mdpi': 48,
        'mipmap-hdpi': 72,
        'mipmap-xhdpi': 96,
        'mipmap-xxhdpi': 144,
        'mipmap-xxxhdpi': 192,
        'mipmap-anydpi-v26': 192,
    }

    # Abrir la imagen original
    img = Image.open(source_image)
    print(f"Imagen original cargada: {img.size}")

    # Generar iconos en cada tamaño
    for folder, size in sizes.items():
        # Redimensionar
        resized = img.resize((size, size), Image.Resampling.LANCZOS)

        # Crear ruta y carpeta si no existe
        folder_path = os.path.join(base_path, folder)
        os.makedirs(folder_path, exist_ok=True)

        # Guardar como PNG
        output_path = os.path.join(folder_path, 'ic_launcher.png')
        resized.save(output_path, 'PNG')
        print(f"✓ Icono creado: {folder}/ic_launcher.png ({size}x{size})")

    print("\n✅ ¡Todos los iconos han sido creados exitosamente!")

except ImportError:
    print("❌ Error: PIL/Pillow no está instalado")
    print("Instala con: pip install pillow")
except Exception as e:
    print(f"❌ Error: {e}")

