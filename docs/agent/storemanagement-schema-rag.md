# storemanagement.sql 鍙叆 RAG 鐨?Schema 鏂囨。妯℃澘

## 1. RAG 缂栧啓鍘熷垯

1. 姣忓紶琛ㄥ崟鐙垚鍗★紝涓嶈鎶婃墍鏈?`CREATE TABLE` 鐩存帴骞抽摵杩涘悜閲忓簱銆?2. 姣忓紶琛ㄩ兘瑕佸啓娓呮鍥涗欢浜嬶細
   - 杩欏紶琛ㄧ浠€涔堜笟鍔?   - 杩欏紶琛ㄧ殑涓婚敭/鍏抽敭瀛楁
   - 瀹冨拰鍝簺琛ㄦ湁鍏崇郴
   - 瀹冭兘鍥炵瓟鍝簺闂
3. 娴佺▼琛ㄥ拰涓绘暟鎹〃鍒嗗紑鍐欍€?4. 鐘舵€佸瓧娈点€佹灇涓惧瓧娈点€佽绠楀瓧娈佃鍗曠嫭鏍囨敞銆?5. 涓€寮犲崱鎺у埗鍦ㄢ€滆兘琚绱㈠懡涓€佽兘琚ぇ妯″瀷鐩存帴鐞嗚В鈥濈殑闀垮害锛屼笉瑕佸お纰庛€?
## 2. 寤鸿鍒囩墖鏂瑰紡

```mermaid
flowchart TD
    A["schema 鎬昏"] --> B["鍩虹涓绘暟鎹?]
    A --> C["搴撳瓨涓績"]
    A --> D["閲囪喘娴佺▼"]
    A --> E["閿€鍞祦绋?]
    A --> F["璋冩嫧 / 鐩樼偣"]
    A --> G["Agent / RAG / 閫氱煡"]

    B --> B1["warehouse / location / product / supplier / customer / user"]
    C --> C1["inventory / inventory_flow"]
    D --> D1["purchase_order / purchase_order_item / stock_in / stock_in_item / stock_in_approval"]
    E --> E1["sales_order / sales_order_item / stock_out / stock_out_item / stock_out_approval"]
    F --> F1["inventory_transfer / inventory_transfer_item / stock_take / stock_take_item"]
    G --> G1["agent_* / rag_* / biz_notification / chat_history"]
```

## 3. 琛ㄥ崱妯℃澘

```md
### 琛ㄥ悕锛歺xx
- 涓枃鍚嶏細
- 鎵€灞炰笟鍔″煙锛?- 涓氬姟鐢ㄩ€旓細
- 涓婚敭锛?- 鍞竴绾︽潫锛?- 鍏抽敭瀛楁锛?- 鐘舵€佸瓧娈碉細
- 鍏宠仈琛細
- 璁＄畻鍙ｅ緞锛?- 甯歌闂硶锛?- 娉ㄦ剰浜嬮」锛?```

## 4. 鍏ㄥ眬鏁版嵁鍒嗗眰

### 4.1 鍩虹涓绘暟鎹?
| 琛ㄥ悕 | 浣滅敤 | 鍏抽敭瀛楁 |
| --- | --- | --- |
| `warehouse` | 浠撳簱涓绘暟鎹?| `warehouse_code`銆乣warehouse_name`銆乣warehouse_type`銆乣status` |
| `location` | 搴撲綅涓绘暟鎹?| `warehouse_id`銆乣location_code`銆乣location_name`銆乣location_type`銆乣status` |
| `product` | 鍟嗗搧涓绘暟鎹?| `sku_code`銆乣barcode`銆乣product_name`銆乣spec`銆乣unit`銆乣sale_price`銆乣purchase_price`銆乣safe_stock`銆乣status` |
| `supplier` | 渚涘簲鍟嗕富鏁版嵁 | `supplier_code`銆乣supplier_name`銆乣supplier_level`銆乣settlement_method`銆乣status` |
| `customer` | 瀹㈡埛涓绘暟鎹?| `customer_code`銆乣customer_name`銆乣customer_level`銆乣industry_type`銆乣credit_limit`銆乣status` |
| `user` | 涓氬姟璐﹀彿 | `username`銆乣real_name`銆乣role`銆乣status` |
| `sys_user` | 绯荤粺璐﹀彿 | `username`銆乣password`銆乣status` |
| `sys_role` | 绯荤粺瑙掕壊 | `role_name` |
| `sys_permission` | 鏉冮檺鐐?| `perm_code` |
| `sys_role_perm` | 瑙掕壊鏉冮檺鍏宠仈 | `role_id`銆乣perm_id` |
| `sys_user_role` | 鐢ㄦ埛瑙掕壊鍏宠仈 | `user_id`銆乣role_id` |
| `system_setting` | 绯荤粺閰嶇疆 | `setting_key`銆乣setting_value`銆乣description` |

### 4.2 搴撳瓨涓績

| 琛ㄥ悕 | 浣滅敤 | 鍏抽敭瀛楁 |
| --- | --- | --- |
| `inventory` | 褰撳墠搴撳瓨蹇収 | `product_id`銆乣warehouse_id`銆乣location_id`銆乣stock_num`銆乣locked_num`銆乣available_num` |
| `inventory_flow` | 搴撳瓨娴佹按璐?| `biz_type`銆乣biz_id`銆乣source_no`銆乣biz_item_id`銆乣change_num`銆乣before_stock`銆乣after_stock` |

### 4.3 閲囪喘涓績

| 琛ㄥ悕 | 浣滅敤 | 鍏抽敭瀛楁 |
| --- | --- | --- |
| `purchase_order` | 閲囪喘鍗曚富琛?| `order_no`銆乣supplier_id`銆乣warehouse_id`銆乣order_date`銆乣expected_arrival_date`銆乣total_amount`銆乣status`銆乣in_status`銆乣apply_in_status` |
| `purchase_order_item` | 閲囪喘鍗曟槑缁?| `order_id`銆乣product_id`銆乣quantity`銆乣unit_price`銆乣subtotal`銆乣received_qty` |
| `stock_in` | 鍏ュ簱鍗曚富琛?| `in_no`銆乣source_type`銆乣source_id`銆乣source_no`銆乣warehouse_id`銆乣supplier_id`銆乣total_num`銆乣status` |
| `stock_in_item` | 鍏ュ簱鍗曟槑缁?| `stock_in_id`銆乣source_item_id`銆乣product_id`銆乣sku_code`銆乣quantity`銆乣location_id` |
| `stock_in_approval` | 鍏ュ簱瀹℃壒璁板綍 | `stock_in_id`銆乣approver_id`銆乣approval_status`銆乣approval_time` |

### 4.4 閿€鍞腑蹇?
| 琛ㄥ悕 | 浣滅敤 | 鍏抽敭瀛楁 |
| --- | --- | --- |
| `sales_order` | 閿€鍞崟涓昏〃 | `order_no`銆乣customer_id`銆乣warehouse_id`銆乣order_date`銆乣total_amount`銆乣status`銆乣out_status`銆乣apply_out_status` |
| `sales_order_item` | 閿€鍞崟鏄庣粏 | `order_id`銆乣product_id`銆乣quantity`銆乣unit_price`銆乣subtotal`銆乣shipped_qty` |
| `stock_out` | 鍑哄簱鍗曚富琛?| `out_no`銆乣source_type`銆乣source_id`銆乣source_no`銆乣warehouse_id`銆乣customer_id`銆乣total_num`銆乣status` |
| `stock_out_item` | 鍑哄簱鍗曟槑缁?| `stock_out_id`銆乣source_item_id`銆乣product_id`銆乣sku_code`銆乣quantity`銆乣location_id` |
| `stock_out_approval` | 鍑哄簱瀹℃壒璁板綍 | `stock_out_id`銆乣approver_id`銆乣approval_status`銆乣approval_time` |

### 4.5 璋冩嫧涓庣洏鐐?
| 琛ㄥ悕 | 浣滅敤 | 鍏抽敭瀛楁 |
| --- | --- | --- |
| `inventory_transfer` | 璋冩嫧鍗曚富琛?| `transfer_no`銆乣transfer_date`銆乣status`銆乣total_num`銆乣create_user`銆乣approve_user` |
| `inventory_transfer_item` | 璋冩嫧鍗曟槑缁?| `transfer_id`銆乣product_id`銆乣quantity`銆乣from_warehouse_id`銆乣from_location_id`銆乣to_warehouse_id`銆乣to_location_id` |
| `stock_take` | 鐩樼偣鍗曚富琛?| `take_no`銆乣warehouse_id`銆乣status` |
| `stock_take_item` | 鐩樼偣鍗曟槑缁?| `stock_take_id`銆乣product_id`銆乣location_id`銆乣system_stock`銆乣real_stock`銆乣diff_num` |

### 4.6 Agent / RAG / 閫氱煡

| 琛ㄥ悕 | 浣滅敤 | 鍏抽敭瀛楁 |
| --- | --- | --- |
| `agent_conversation` | 浼氳瘽涓昏〃 | `user_id`銆乣title`銆乣summary` |
| `agent_message` | 浼氳瘽娑堟伅 | `conversation_id`銆乣user_id`銆乣role`銆乣message_type`銆乣content` |
| `agent_entity_memory` | 瀹炰綋璁板繂 | `conversation_id`銆乣entity_type`銆乣entity_key`銆乣entity_name`銆乣metadata_json` |
| `agent_trace` | 鏁存璇锋眰杞ㄨ抗 | `original_question`銆乣corrected_question`銆乣route`銆乣intent`銆乣answer`銆乣success` |
| `agent_trace_step` | 鍒嗘鎵ц杞ㄨ抗 | `trace_id`銆乣step_no`銆乣step_type`銆乣action_type`銆乣sql_text`銆乣data_json`銆乣row_count` |
| `rag_document` | RAG 鏂囨。涓昏〃 | `file_name`銆乣file_type`銆乣sha256`銆乣status`銆乣parent_chunk_count`銆乣child_chunk_count` |
| `rag_parent_chunk` | 鐖跺垏鐗?| `document_id`銆乣chunk_no`銆乣title`銆乣content`銆乣token_estimate` |
| `biz_notification` | 涓氬姟閫氱煡 | `message_key`銆乣biz_type`銆乣biz_id`銆乣biz_no`銆乣title`銆乣content`銆乣level`銆乣target_role`銆乣target_user_id`銆乣is_read` |
| `chat_history` | 鏃ц亰澶╄褰?| `user_id`銆乣role`銆乣content` |

## 5. 閲嶇偣娴佺▼鍗?
### 5.1 搴撳瓨閫昏緫

- `inventory` 鏄綋鍓嶅簱瀛樺揩鐓с€?- `stock_num` 琛ㄧず鎬诲簱瀛橈紝`locked_num` 琛ㄧず閿佸畾搴撳瓨銆?- `available_num` 閫氬父鎸?`stock_num - locked_num` 璁＄畻銆?- `inventory_flow` 璁板綍姣忎竴娆″簱瀛樺彉鍖栵紝閫傚悎鍋氬璁″拰杩芥函銆?- 鍏稿瀷闂锛?  - 鏌愪粨搴撴煇鍟嗗搧褰撳墠鏈夊灏戝簱瀛?  - 鍝簺鍗曟嵁瀵艰嚧搴撳瓨鍙樺寲
  - 鏌愭鏃堕棿搴撳瓨鍙樺寲瓒嬪娍

### 5.2 閲囪喘娴佺▼

- 閲囪喘涓婚摼璺敱 `purchase_order` + `purchase_order_item` 琛ㄨ揪銆?- 閲囪喘鍒拌揣鍚庤繘鍏?`stock_in` + `stock_in_item`銆?- 瀹℃壒杩囩▼鐢?`stock_in_approval` 璁板綍銆?- 鍏ュ簱瀹屾垚鍚庢洿鏂?`inventory`锛屽悓鏃跺啓鍏?`inventory_flow`銆?- 鍏稿瀷闂锛?  - 鏌愪緵搴斿晢鏈€杩戦噰璐簡浠€涔?  - 鏌愰噰璐崟鍒拌揣浜嗗灏?  - 鏌愬晢鍝佽繕鏈夊灏戞湭鍏ュ簱鏁伴噺

### 5.3 閿€鍞祦绋?
- 閿€鍞富閾捐矾鐢?`sales_order` + `sales_order_item` 琛ㄨ揪銆?- 鍙戣揣鎵ц钀藉埌 `stock_out` + `stock_out_item`銆?- 瀹℃壒杩囩▼鐢?`stock_out_approval` 璁板綍銆?- 鍑哄簱瀹屾垚鍚庢洿鏂?`inventory`锛屽悓鏃跺啓鍏?`inventory_flow`銆?- 鍏稿瀷闂锛?  - 鏌愬鎴蜂笅浜嗗摢浜涜鍗?  - 鏌愰攢鍞崟鍑哄簱浜嗗灏?  - 鏌愬晢鍝佹槸鍚﹀瓨鍦ㄧ己璐ч闄?
### 5.4 璋冩嫧娴佺▼

- `inventory_transfer` 鐢ㄤ簬璺ㄤ粨鎴栬法搴撲綅璋冩嫧銆?- 鏄庣粏鍦?`inventory_transfer_item`銆?- 璋冩嫧鍓嶅悗闇€瑕佸垎鍒‘璁ゆ簮浠撳拰鐩爣浠撲綅缃€?- 璋冩嫧瀹屾垚鍚庨€氬父浼氬悓姝ユ洿鏂板簱瀛樺揩鐓у拰娴佹按銆?- 鍏稿瀷闂锛?  - 鏌愪粨搴撴槸鍚︽湁鍙皟鎷ㄥ簱瀛?  - 鏌愯皟鎷ㄥ崟鏄惁瀹屾垚
  - 鍝簺鍟嗗搧浠庡摢涓簱浣嶈皟鍒颁簡鍝釜搴撲綅

### 5.5 鐩樼偣娴佺▼

- `stock_take` 鏄洏鐐逛富琛ㄣ€?- `stock_take_item` 璁板綍绯荤粺搴撳瓨銆佸疄鐩樺簱瀛樺拰宸紓銆?- `system_stock` 涓?`real_stock` 鐨勫樊棰濆啓鍏?`diff_num`銆?- 鐩樼偣缁撴灉閫氬父鐢ㄤ簬淇搴撳瓨鍜岃ˉ鍏呮祦姘淬€?- 鍏稿瀷闂锛?  - 鏌愪粨搴撶洏鐐瑰樊寮傛湁澶氬ぇ
  - 鍝簺鍟嗗搧鐩樼泩鎴栫洏浜?
### 5.6 閫氱煡涓庤拷韪?
- `biz_notification` 鐢ㄦ潵鎵胯浇涓氬姟閫氱煡鍜屽墠绔緟鍔炪€?- `message_key` 閫傚悎鍋氬箓绛夐敭銆?- `agent_trace` 璁板綍涓€娆￠棶绛旀垨鍒嗘瀽璇锋眰鐨勬€昏繃绋嬨€?- `agent_trace_step` 璁板綍姣忎竴姝ユ墽琛岀粏鑺傦紝閫傚悎鎺掓煡 NL2SQL 鍜屽伐鍏疯皟鐢ㄩ棶棰樸€?
## 6. 鐘舵€佸瓧娈靛缓璁啓娉?
> 涓嬮潰鏄?RAG 鏂囨。涓缓璁繚鐣欑殑鐘舵€佹弿杩版柟寮忋€傚叿浣撳彇鍊间互椤圭洰浠ｇ爜涓哄噯銆?
- `purchase_order.status`锛氶噰璐崟鐘舵€?- `purchase_order.in_status`锛氬叆搴撹繘搴︼紝閫氬父鎻忚堪涓烘湭鍏ュ簱銆侀儴鍒嗗叆搴撱€佸叏閮ㄥ叆搴?- `purchase_order.apply_in_status`锛氭槸鍚﹀凡鍙戣捣鍏ュ簱鐢宠
- `sales_order.status`锛氶攢鍞崟鐘舵€?- `sales_order.out_status`锛氬嚭搴撹繘搴︼紝閫氬父鎻忚堪涓烘湭鍑哄簱銆侀儴鍒嗗嚭搴撱€佸叏閮ㄥ嚭搴?- `sales_order.apply_out_status`锛氭槸鍚﹀凡鍙戣捣鍑哄簱鐢宠
- `stock_in.status`锛氬叆搴撳崟鐘舵€?- `stock_out.status`锛氬嚭搴撳崟鐘舵€?- `inventory_transfer.status`锛氳皟鎷ㄥ崟鐘舵€?- `stock_take.status`锛氱洏鐐瑰崟鐘舵€?- `biz_notification.is_read`锛氭槸鍚﹀凡璇?
## 7. NL2SQL 鍏ュ簱寤鸿

1. 鍏堟妸琛ㄥ崱鍐欐垚鑷劧璇█锛屽啀鍏ュ悜閲忓簱銆?2. 姣忓紶琛ㄧ殑瀛楁璇存槑閲屾渶濂藉甫涓枃鍒悕銆?3. 瀵光€滀富琛?+ 鏄庣粏琛?+ 鐘舵€佸瓧娈?+ 鍏宠仈琛ㄢ€濅竴璧峰啓锛屾晥鏋滄瘮鍙斁 DDL 濂藉緢澶氥€?4. 璁＄畻瀛楁瑕佹槑纭啓鍏紡锛屼緥濡傦細
   - `available_num = stock_num - locked_num`
5. 鏌ヨ鎰忓浘瑕佹寜涓氬姟璇濇湳鍐欙細
   - 鈥滄渶杩戝叆搴撶殑閲囪喘鍗曗€?   - 鈥滄煇瀹㈡埛鏈彂璐ц鍗曗€?   - 鈥滀粨搴撶己璐у晢鍝佲€?   - 鈥滅洏鐐瑰樊寮傛槑缁嗏€?
## 8. 鍙洿鎺ュ鍒剁殑琛ュ厖妯℃澘

```md
### 琛ㄥ悕锛歱urchase_order
- 涓枃鍚嶏細閲囪喘鍗曚富琛?- 鎵€灞炰笟鍔″煙锛氶噰璐腑蹇?- 涓氬姟鐢ㄩ€旓細璁板綍渚涘簲鍟嗛噰璐鍗曘€佸鏍哥姸鎬併€佸叆搴撹繘搴︿笌鐢宠淇℃伅
- 涓婚敭锛歩d
- 鍏抽敭瀛楁锛歰rder_no銆乻upplier_id銆亀arehouse_id銆乷rder_date銆乪xpected_arrival_date銆乼otal_amount
- 鐘舵€佸瓧娈碉細status銆乮n_status銆乤pply_in_status
- 鍏宠仈琛細purchase_order_item銆乻tock_in銆乻tock_in_item
- 璁＄畻鍙ｅ緞锛氭寜璁㈠崟鏄庣粏姹囨€?total_amount锛涘叆搴撹繘搴︾敱 received_qty / quantity 璁＄畻
- 甯歌闂硶锛氳繖涓噰璐崟鍒拌揣浜嗗悧锛熻繕鏈夊灏戞湭鍏ュ簱锛熸煇渚涘簲鍟嗘渶杩戜笅浜嗗摢浜涢噰璐崟锛?- 娉ㄦ剰浜嬮」锛氭煡璇㈡椂瑕佸尯鍒嗚鍗曠姸鎬佸拰鍏ュ簱杩涘害鐘舵€?```

```md
### 琛ㄥ悕锛歩nventory
- 涓枃鍚嶏細褰撳墠搴撳瓨蹇収
- 鎵€灞炰笟鍔″煙锛氬簱瀛樹腑蹇?- 涓氬姟鐢ㄩ€旓細璁板綍鍟嗗搧鍦ㄤ粨搴撳拰搴撲綅涓婄殑瀹炴椂搴撳瓨銆侀攣瀹氬簱瀛樺拰鍙敤搴撳瓨
- 涓婚敭锛歩d
- 鍏抽敭瀛楁锛歱roduct_id銆亀arehouse_id銆乴ocation_id銆乻tock_num銆乴ocked_num銆乤vailable_num
- 鐘舵€佸瓧娈碉細鏃犵嫭绔嬬姸鎬佸瓧娈?- 鍏宠仈琛細product銆亀arehouse銆乴ocation銆乮nventory_flow
- 璁＄畻鍙ｅ緞锛歛vailable_num = stock_num - locked_num
- 甯歌闂硶锛氭煇浠撴煇搴撲綅杩樻湁澶氬皯鍙敤搴撳瓨锛熷摢浜涘晢鍝佸簱瀛樹綆浜庡畨鍏ㄧ嚎锛?- 娉ㄦ剰浜嬮」锛氳繖鏄綋鍓嶅簱瀛樺揩鐓э紝涓嶆槸鍘嗗彶娴佹按
```
