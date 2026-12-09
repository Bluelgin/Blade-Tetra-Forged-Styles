import argparse, json, gzip
from pathlib import Path
from meshio_game import *
from parts_kernel import blade_mesh,handle_mesh
FORMS=['katana','orthodox','wakizashi','nodachi'];HILTS=['wrapped','swift','stable']
def build(base,out,envelopes=None):
 fixtures=json.loads(gzip.decompress(Path(envelopes).read_bytes())) if envelopes else None
 out.mkdir(exist_ok=True,parents=True);result={}
 for form in FORMS:
  old=Mesh(*fixtures['blade_'+form]) if fixtures else split_obj(base/(form+'_basic_simple_wrapped.obj'))['blade'].cats('blade')
  mesh=Mesh.from_faces(blade_mesh(form,*old.bounds(),old));write_obj(out/f'part_blade_{form}.obj',{'blade':mesh});result[form]=len(mesh)
 for h in HILTS:
  old=Mesh(*fixtures['grip_'+h]) if fixtures else split_obj(base/f'katana_basic_simple_{h}.obj')['blade'].cats('grip')
  mesh=Mesh.from_faces(handle_mesh(h,*old.bounds()));write_obj(out/f'part_grip_{h}.obj',{'blade':mesh});result[h]=len(mesh)
 print(json.dumps(result));(out/'counts.json').write_text(json.dumps(result,indent=2)+'\n')
if __name__=='__main__':
 a=argparse.ArgumentParser();a.add_argument('--base',type=Path);a.add_argument('--envelopes',type=Path);a.add_argument('--out',type=Path,required=True);p=a.parse_args();build(p.base,p.out,p.envelopes or (None if p.base else Path(__file__).parent/'profiles/shape-envelopes-v1.json.gz'))
