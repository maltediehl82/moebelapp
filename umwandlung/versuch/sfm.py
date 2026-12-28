import pycolmap as p,os,time,shutil
shutil.rmtree('sp',ignore_errors=True);os.path.exists('db.db') and os.remove('db.db');os.makedirs('sp');t=time.time()
eo=p.FeatureExtractionOptions();eo.max_image_size=1280;eo.sift.max_num_features=3000
p.extract_features('db.db','im',camera_mode=p.CameraMode.SINGLE,extraction_options=eo);print('Merkmale',time.time()-t)
p.match_sequential('db.db');print('Zuordnung',time.time()-t)
m=p.incremental_mapping('db.db','im','sp');print('Kameraweg',time.time()-t)
for k,r in m.items():print(k,r.summary());print([c.params for c in r.cameras.values()])
