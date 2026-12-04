-- US16: the type of a ride. The rides started before it were all by bike.
ALTER TABLE ride ADD COLUMN type TEXT NOT NULL DEFAULT 'cycling' CHECK (type IN ('cycling', 'running', 'walking'));
