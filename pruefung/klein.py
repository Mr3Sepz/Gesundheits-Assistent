import glob,os
from PIL import Image
for f in glob.glob('bilder/*.png'):
    try: i=Image.open(f).convert('RGB'); i.thumbnail((540,1200)); i.save(f[:-4]+'.jpg',quality=82)
    except Exception as e: print(e)
    os.remove(f)
