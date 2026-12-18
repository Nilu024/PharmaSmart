import re, os
ROOT=os.environ.get('PS_JAVA','src/main/java/com/pharmasmart/')+''
def snake(n): return re.sub(r'([a-z0-9])([A-Z])', r'\1_\2', n).lower()
def cap(n): return n[0].upper()+n[1:]
# field: (name, type[, opts])  types: L I S<n> T D<p>,<s> DATE DT B E:X J C64 R:X ; opts: c=col cts uts ver
E = {}
def ent(name, table, *fields): E[name]=(table, fields)
S='S100'
ent('Role','roles',('id','L'),('roleName','S50'),('description','S255'))
ent('Category','categories',('id','L'),('categoryName',S),('description','S255'),('status','S20'))
ent('Manufacturer','manufacturers',('id','L'),('manufacturerName','S150'),('contactNumber','S20'),('email','S150'),('address','T'))
ent('Medicine','medicines',('id','L'),('medicineName','S150'),('brandName','S150'),('category','R:Category'),('manufacturer','R:Manufacturer'),('dosageForm','S50'),('strength','S50'),('prescriptionCategory','E:DrugSchedule'),('hsnCode','S20'),('gstRate','D5,2'),('packSize','I'),('reorderLevel','D12,3'),('status','S20'),('barcode','S50'))
ent('ActiveIngredient','active_ingredients',('id','L'),('ingredientName','S150'),('standardName','S150'),('description','T'))
ent('MedicineIngredient','medicine_ingredients',('id','L'),('medicine','R:Medicine'),('ingredient','R:ActiveIngredient'),('strengthValue','D10,3'),('strengthUnit','S30'))
ent('MedicineUnit','medicine_units',('id','L'),('medicine','R:Medicine'),('unitName','S30'),('unitsPerBaseUnit','D12,3'),('baseUnit','B','c=is_base_unit'))
ent('MedicineBatch','medicine_batches',('id','L'),('medicine','R:Medicine'),('batchNumber',S),('manufacturingDate','DATE'),('expiryDate','DATE'),('purchasePrice','D12,4'),('mrp','D12,4'),('sellingPrice','D12,4'),('availableQuantity','D12,3'),('reservedQuantity','D12,3'),('version','L','ver'),('status','E:BatchStatus'))
ent('StockMovement','stock_movements',('id','L'),('batch','R:MedicineBatch'),('movementType','S30'),('quantity','D12,3'),('referenceType','S50'),('referenceId','L'),('previousQuantity','D12,3'),('newQuantity','D12,3'),('performedBy','R:User'),('reason','T'),('createdAt','DT','cts'))
ent('Supplier','suppliers',('id','L'),('supplierName','S150'),('contactPerson',S),('phone','S20'),('email','S150'),('gstNumber','S30'),('address','T'),('status','S20'))
ent('PurchaseOrder','purchase_orders',('id','L'),('orderNumber','S50'),('supplier','R:Supplier'),('orderDate','DATE'),('expectedDeliveryDate','DATE'),('totalAmount','D12,2'),('status','S30'),('createdBy','R:User'),('createdAt','DT','cts'))
ent('PurchaseOrderItem','purchase_order_items',('id','L'),('purchaseOrder','R:PurchaseOrder'),('medicine','R:Medicine'),('orderedQuantity','D12,3'),('unitPurchasePrice','D12,4'),('expectedMrp','D12,4'),('taxRate','D5,2'),('totalAmount','D12,2'),('unitName','S30'),('orderedUnitQuantity','D12,3'))
ent('GoodsReceipt','goods_receipts',('id','L'),('receiptNumber','S50'),('purchaseOrder','R:PurchaseOrder'),('supplierInvoiceNumber',S),('receivedDate','DATE'),('receivedBy','R:User'),('totalReceivedValue','D12,2'),('status','S30'))
ent('GoodsReceiptItem','goods_receipt_items',('id','L'),('goodsReceipt','R:GoodsReceipt'),('purchaseOrderItem','R:PurchaseOrderItem'),('medicine','R:Medicine'),('batchNumber',S),('manufacturingDate','DATE'),('expiryDate','DATE'),('receivedQuantity','D12,3'),('acceptedQuantity','D12,3'),('rejectedQuantity','D12,3'),('purchasePrice','D12,4'),('mrp','D12,4'),('batch','R:MedicineBatch'))
ent('Customer','customers',('id','L'),('customerName','S150'),('phone','S20'),('email','S150'),('address','T'),('stateCode','S2'),('gstin','S15'),('createdAt','DT','cts'))
ent('Sale','sales',('id','L'),('invoiceNumber','S50'),('customer','R:Customer'),('cashier','R:User'),('saleDate','DT'),('subtotal','D12,2'),('discountAmount','D12,2'),('taxAmount','D12,2'),('grandTotal','D12,2'),('paymentStatus','S30'),('saleStatus','S30'),('idempotencyKey',S),('createdAt','DT','cts'))
ent('SaleItem','sale_items',('id','L'),('sale','R:Sale'),('medicine','R:Medicine'),('batch','R:MedicineBatch'),('unitSold','S30'),('quantity','D12,3'),('baseQuantity','D12,3'),('unitPrice','D12,2'),('discountAmount','D12,2'),('taxRate','D5,2'),('hsnCode','S20'),('cgstAmount','D12,2'),('sgstAmount','D12,2'),('igstAmount','D12,2'),('totalAmount','D12,2'))
ent('Payment','payments',('id','L'),('sale','R:Sale'),('paymentMethod','S30'),('amount','D12,2'),('transactionReference',S),('paymentDate','DT'),('paymentStatus','S30'))
ent('FefoOverride','fefo_overrides',('id','L'),('saleItem','R:SaleItem'),('suggestedBatch','R:MedicineBatch'),('actualBatch','R:MedicineBatch'),('reason','T'),('approvedBy','R:User'),('createdAt','DT','cts'))
ent('ExpiryAction','expiry_actions',('id','L'),('batch','R:MedicineBatch'),('actionType','S30'),('valueAtRisk','D12,2'),('status','S30'),('decidedBy','R:User'),('decisionDate','DT'),('remarks','T'),('createdAt','DT','cts'))
ent('Prescription','prescriptions',('id','L'),('prescriptionNumber','S50'),('customer','R:Customer'),('doctorName','S150'),('doctorRegistrationNumber',S),('prescriptionDate','DATE'),('documentPath','S500'),('documentContentType',S),('documentSizeBytes','L'),('documentSha256','C64'),('verifiedBy','R:User'),('verificationStatus','S30'),('createdAt','DT','cts'))
ent('PrescriptionItem','prescription_items',('id','L'),('prescription','R:Prescription'),('medicine','R:Medicine'),('prescribedQuantity','D12,3'),('dosageInstructions','T'),('duration','S50'))
ent('RestrictedDrugRegister','restricted_drug_register',('id','L'),('sale','R:Sale'),('saleItem','R:SaleItem'),('prescription','R:Prescription'),('medicine','R:Medicine'),('batch','R:MedicineBatch'),('patientName','S150'),('patientAddress','T'),('prescriberName','S150'),('prescriberRegistrationNo',S),('quantityDispensed','D12,3'),('dispensedBy','R:User'),('dispensedAt','DT'))
ent('SalesReturn','sales_returns',('id','L'),('returnNumber','S50'),('sale','R:Sale'),('returnedBy','R:User'),('returnDate','DT'),('totalRefund','D12,2'),('reason','T'),('status','S30'))
ent('SalesReturnItem','sales_return_items',('id','L'),('salesReturn','R:SalesReturn'),('saleItem','R:SaleItem'),('batch','R:MedicineBatch'),('returnQuantity','D12,3'),('itemCondition','S50'),('restockQuantity','D12,3'))
ent('PurchaseReturn','purchase_returns',('id','L'),('supplier','R:Supplier'),('purchaseOrder','R:PurchaseOrder'),('returnNumber','S50'),('returnDate','DATE'),('reason','T'),('totalAmount','D12,2'),('status','S30'))
ent('PurchaseReturnItem','purchase_return_items',('id','L'),('purchaseReturn','R:PurchaseReturn'),('batch','R:MedicineBatch'),('quantity','D12,3'),('unitPrice','D12,4'),('totalAmount','D12,2'))
ent('Notification','notifications',('id','L'),('title','S150'),('message','T'),('notificationType','S50'),('recipient','R:User'),('referenceType','S50'),('referenceId','L'),('read','B','c=is_read'),('createdAt','DT','cts'))
ent('ReorderSuggestion','reorder_suggestions',('id','L'),('medicine','R:Medicine'),('suggestedQuantity','D12,3'),('currentStock','D12,3'),('averageDailySales','D12,3'),('leadTimeDays','I'),('suggestedSupplier','R:Supplier'),('status','S30'),('generatedAt','DT','cts'),('reviewedBy','R:User'))
ent('AuditLog','audit_logs',('id','L'),('user','R:User'),('action',S),('entityName',S),('entityId','L'),('oldValues','J'),('newValues','J'),('ipAddress','S50'),('createdAt','DT','cts'))
ent('SystemSetting','system_settings',('id','L'),('settingKey',S),('settingValue','T'),('description','S255'),('updatedBy','R:User'),('updatedAt','DT','uts'))
ent('User','users',('id','L'),('fullName',S),('email','S150'),('password','S255'),('phone','S20'),('status','S20'),('createdAt','DT','cts'),('updatedAt','DT','uts'))

JT={'L':'Long','I':'Integer','T':'String','DATE':'LocalDate','DT':'LocalDateTime','B':'boolean','J':'String','C64':'String'}
def jtype(t):
    if t in JT: return JT[t]
    if t[0]=='S': return 'String'
    if t[0]=='D' and ',' in t: return 'BigDecimal'
    return t.split(':')[1]
def gen_entity(name):
    table, fields = E[name]
    o=['package com.pharmasmart.entity;','',
       'import java.math.BigDecimal;','import java.time.LocalDate;','import java.time.LocalDateTime;','import java.util.HashSet;','import java.util.Set;',
       'import com.pharmasmart.constants.BatchStatus;','import com.pharmasmart.constants.DrugSchedule;','import jakarta.persistence.*;',
       'import org.hibernate.annotations.CreationTimestamp;','import org.hibernate.annotations.JdbcTypeCode;','import org.hibernate.annotations.UpdateTimestamp;','import org.hibernate.type.SqlTypes;','']
    if name=='AuditLog': o.insert(-1,'import org.hibernate.annotations.Immutable;')
    o+=['/** Maps table {}. Generated by gen_entities.py; relations are unidirectional and lazy. */'.format(table),'@Entity']
    if name=='AuditLog': o.append('@Immutable')
    o+=['@Table(name = "%s")'%table,'public class %s {'%name,'']
    acc=[]
    for f in fields:
        n,t=f[0],f[1]; opts=f[2] if len(f)>2 else ''
        col=None
        if opts.startswith('c='): col=opts[2:]
        jt=jtype(t)
        if n=='id':
            o+=['    @Id','    @GeneratedValue(strategy = GenerationType.IDENTITY)']
        elif t.startswith('R:'):
            c=col or (snake(n) if n.endswith('By') else snake(n)+'_id')
            o+=['    @ManyToOne(fetch = FetchType.LAZY)','    @JoinColumn(name = "%s")'%c]
        else:
            c=col or snake(n)
            if opts=='ver': o.append('    @Version')
            if opts=='cts': o.append('    @CreationTimestamp')
            if opts=='uts': o.append('    @UpdateTimestamp')
            if t=='T': o.append('    @Column(name = "%s", columnDefinition = "text")'%c)
            elif t=='J': o+=['    @JdbcTypeCode(SqlTypes.JSON)','    @Column(name = "%s", columnDefinition = "json")'%c]
            elif t=='C64': o+=['    @JdbcTypeCode(SqlTypes.CHAR)','    @Column(name = "%s", columnDefinition = "char(64)")'%c]
            elif t[0]=='D' and ',' in t: p,s=t[1:].split(','); o.append('    @Column(name = "%s", precision = %s, scale = %s)'%(c,p,s))
            elif t[0]=='S' and t!='S': o.append('    @Column(name = "%s", length = %s)'%(c,t[1:]))
            else: o.append('    @Column(name = "%s")'%c)
            if t.startswith('E:'): o.insert(len(o)-1,'    @Enumerated(EnumType.STRING)')
        init=''
        pass
        o.append('    private %s %s%s;'%(jt,n,init)); o.append('')
        g=('is' if jt=='boolean' else 'get')+cap(n)
        acc.append('    public %s %s() { return %s; }'%(jt,g,n))
        acc.append('    public void set%s(%s %s) { this.%s = %s; }'%(cap(n),jt,n,n,n))
    if name=='User':
        o+=['    @ManyToMany(fetch = FetchType.EAGER)','    @JoinTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"), inverseJoinColumns = @JoinColumn(name = "role_id"))','    private Set<Role> roles = new HashSet<>();','']
        acc+=['    public Set<Role> getRoles() { return roles; }','    public void setRoles(Set<Role> roles) { this.roles = roles; }',
              '    public boolean isActive() { return "ACTIVE".equals(status); }']
    if name=='AuditLog':  # immutable: drop setters? keep for construction but entity is @Immutable
        pass
    o+=acc+['}','']
    return '\n'.join(o)

REPO = {
'User':['Optional<User> findByEmailIgnoreCase(String email);','boolean existsByEmailIgnoreCase(String email);',
 '@Query("select u from User u where lower(u.fullName) like lower(concat(\'%\', :q, \'%\')) or lower(u.email) like lower(concat(\'%\', :q, \'%\'))") Page<User> search(@Param("q") String q, Pageable p);'],
'Role':['Optional<Role> findByRoleName(String name);'],
'Category':['@Query("select c from Category c where lower(c.categoryName) like lower(concat(\'%\', :q, \'%\'))") Page<Category> search(@Param("q") String q, Pageable p);','List<Category> findByStatusOrderByCategoryName(String status);'],
'Manufacturer':['@Query("select m from Manufacturer m where lower(m.manufacturerName) like lower(concat(\'%\', :q, \'%\'))") Page<Manufacturer> search(@Param("q") String q, Pageable p);','List<Manufacturer> findAllByOrderByManufacturerName();'],
'ActiveIngredient':['@Query("select a from ActiveIngredient a where lower(a.ingredientName) like lower(concat(\'%\', :q, \'%\'))") Page<ActiveIngredient> search(@Param("q") String q, Pageable p);','List<ActiveIngredient> findAllByOrderByIngredientName();'],
'Supplier':['@Query("select s from Supplier s where lower(s.supplierName) like lower(concat(\'%\', :q, \'%\')) or lower(s.gstNumber) like lower(concat(\'%\', :q, \'%\'))") Page<Supplier> search(@Param("q") String q, Pageable p);','List<Supplier> findByStatusOrderBySupplierName(String status);'],
'Customer':['@Query("select c from Customer c where lower(c.customerName) like lower(concat(\'%\', :q, \'%\')) or c.phone like concat(\'%\', :q, \'%\')") Page<Customer> search(@Param("q") String q, Pageable p);'],
'Medicine':['@Query("select m from Medicine m where lower(m.medicineName) like lower(concat(\'%\', :q, \'%\')) or lower(m.brandName) like lower(concat(\'%\', :q, \'%\')) or m.barcode = :q") Page<Medicine> search(@Param("q") String q, Pageable p);',
 '@Query("select m from Medicine m where m.status = \'ACTIVE\' and (lower(m.medicineName) like lower(concat(\'%\', :q, \'%\')) or lower(m.brandName) like lower(concat(\'%\', :q, \'%\')) or m.barcode = :q) order by m.medicineName") List<Medicine> searchActive(@Param("q") String q, Pageable p);',
 'Optional<Medicine> findByBarcode(String barcode);','Optional<Medicine> findFirstByMedicineNameIgnoreCase(String name);','List<Medicine> findByStatusOrderByMedicineName(String status);'],
'MedicineUnit':['List<MedicineUnit> findByMedicineIdOrderByUnitsPerBaseUnitAsc(Long medicineId);','Optional<MedicineUnit> findByMedicineIdAndUnitNameIgnoreCase(Long medicineId, String unitName);','@Modifying @Query("delete from MedicineUnit u where u.medicine.id = :id") void deleteByMedicine(@Param("id") Long id);'],
'MedicineIngredient':['@Query("select i from MedicineIngredient i join fetch i.ingredient where i.medicine.id = :id") List<MedicineIngredient> findByMedicine(@Param("id") Long id);','@Query("select i from MedicineIngredient i join fetch i.ingredient join fetch i.medicine") List<MedicineIngredient> findAllWithRefs();','@Modifying @Query("delete from MedicineIngredient i where i.medicine.id = :id") void deleteByMedicine(@Param("id") Long id);'],
'MedicineBatch':[
 '@Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select b from MedicineBatch b where b.medicine.id = :mid and b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate >= :today and (b.availableQuantity - b.reservedQuantity) > 0 order by b.expiryDate asc, b.id asc") List<MedicineBatch> lockEligible(@Param("mid") Long mid, @Param("today") LocalDate today);',
 '@Query("select b from MedicineBatch b where b.medicine.id = :mid and b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate >= :today and (b.availableQuantity - b.reservedQuantity) > 0 order by b.expiryDate asc, b.id asc") List<MedicineBatch> findEligible(@Param("mid") Long mid, @Param("today") LocalDate today);',
 '@Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select b from MedicineBatch b where b.id = :id") Optional<MedicineBatch> lockById(@Param("id") Long id);',
 '@Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select b from MedicineBatch b where b.medicine.id = :mid and b.batchNumber = :bn") Optional<MedicineBatch> lockByMedicineAndNumber(@Param("mid") Long mid, @Param("bn") String bn);',
 '@Query(value = "select b from MedicineBatch b join fetch b.medicine m where (lower(m.medicineName) like lower(concat(\'%\', :q, \'%\')) or lower(b.batchNumber) like lower(concat(\'%\', :q, \'%\'))) and b.status in :statuses", countQuery = "select count(b) from MedicineBatch b join b.medicine m where (lower(m.medicineName) like lower(concat(\'%\', :q, \'%\')) or lower(b.batchNumber) like lower(concat(\'%\', :q, \'%\'))) and b.status in :statuses") Page<MedicineBatch> search(@Param("q") String q, @Param("statuses") Collection<BatchStatus> statuses, Pageable p);',
 '@Query("select b from MedicineBatch b join fetch b.medicine where b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.availableQuantity > 0 and b.expiryDate between :from and :to order by b.expiryDate, b.id") List<MedicineBatch> findExpiring(@Param("from") LocalDate from, @Param("to") LocalDate to);',
 '@Query("select b from MedicineBatch b join fetch b.medicine where b.status in (com.pharmasmart.constants.BatchStatus.ACTIVE, com.pharmasmart.constants.BatchStatus.EXPIRED) and b.availableQuantity > 0 and b.expiryDate < :today order by b.expiryDate") List<MedicineBatch> findExpiredWithStock(@Param("today") LocalDate today);',
 '@Query("select b from MedicineBatch b where b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate < :today") List<MedicineBatch> findActivePastExpiry(@Param("today") LocalDate today);',
 '@Query("select coalesce(sum(b.availableQuantity - b.reservedQuantity), 0) from MedicineBatch b where b.medicine.id = :mid and b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate >= :today") BigDecimal usableStock(@Param("mid") Long mid, @Param("today") LocalDate today);',
 '@Query("select b from MedicineBatch b join fetch b.medicine where b.availableQuantity > 0 order by b.medicine.medicineName, b.expiryDate") List<MedicineBatch> findAllInStock();'],
'StockMovement':['Page<StockMovement> findByBatchId(Long batchId, Pageable p);'],
'PurchaseOrder':['Page<PurchaseOrder> findAllByOrderByIdDesc(Pageable p);'],
'PurchaseOrderItem':['List<PurchaseOrderItem> findByPurchaseOrderIdOrderByIdAsc(Long poId);'],
'GoodsReceipt':['List<GoodsReceipt> findByPurchaseOrderIdOrderByIdDesc(Long poId);'],
'GoodsReceiptItem':['List<GoodsReceiptItem> findByGoodsReceiptId(Long id);','@Query("select coalesce(sum(i.acceptedQuantity), 0) from GoodsReceiptItem i where i.purchaseOrderItem.id = :id") BigDecimal acceptedFor(@Param("id") Long poItemId);'],
'Sale':['Optional<Sale> findByIdempotencyKey(String key);','@Query(value = "select s from Sale s left join fetch s.customer c where :q = \'\' or lower(s.invoiceNumber) like lower(concat(\'%\', :q, \'%\')) or lower(c.customerName) like lower(concat(\'%\', :q, \'%\'))", countQuery = "select count(s) from Sale s left join s.customer c where :q = \'\' or lower(s.invoiceNumber) like lower(concat(\'%\', :q, \'%\')) or lower(c.customerName) like lower(concat(\'%\', :q, \'%\'))") Page<Sale> search(@Param("q") String q, Pageable p);'],
'SaleItem':['@Query("select i from SaleItem i join fetch i.medicine join fetch i.batch where i.sale.id = :id order by i.id") List<SaleItem> findBySale(@Param("id") Long saleId);'],
'Payment':['List<Payment> findBySaleId(Long saleId);'],
'ExpiryAction':['@Query("select a from ExpiryAction a join fetch a.batch b join fetch b.medicine where a.status in :statuses order by a.valueAtRisk desc") List<ExpiryAction> findByStatuses(@Param("statuses") Collection<String> statuses);','Optional<ExpiryAction> findFirstByBatchIdAndStatusIn(Long batchId, Collection<String> statuses);'],
'Prescription':['@Query(value = "select p from Prescription p left join fetch p.customer c where :q = \'\' or lower(p.prescriptionNumber) like lower(concat(\'%\', :q, \'%\')) or lower(p.doctorName) like lower(concat(\'%\', :q, \'%\')) or lower(c.customerName) like lower(concat(\'%\', :q, \'%\'))", countQuery = "select count(p) from Prescription p left join p.customer c where :q = \'\' or lower(p.prescriptionNumber) like lower(concat(\'%\', :q, \'%\')) or lower(p.doctorName) like lower(concat(\'%\', :q, \'%\')) or lower(c.customerName) like lower(concat(\'%\', :q, \'%\'))") Page<Prescription> search(@Param("q") String q, Pageable p);','@Query("select p from Prescription p left join fetch p.customer where p.verificationStatus = \'VERIFIED\' order by p.id desc") List<Prescription> findVerified();'],
'PrescriptionItem':['@Query("select i from PrescriptionItem i join fetch i.medicine where i.prescription.id = :id order by i.id") List<PrescriptionItem> findByPrescription(@Param("id") Long id);','boolean existsByPrescriptionIdAndMedicineId(Long prescriptionId, Long medicineId);'],
'RestrictedDrugRegister':['@Query(value = "select r from RestrictedDrugRegister r join fetch r.medicine join fetch r.batch where r.dispensedAt >= :from and r.dispensedAt < :to order by r.dispensedAt desc", countQuery = "select count(r) from RestrictedDrugRegister r where r.dispensedAt >= :from and r.dispensedAt < :to") Page<RestrictedDrugRegister> between(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable p);',
 '@Query("select r from RestrictedDrugRegister r join fetch r.medicine join fetch r.batch join fetch r.sale join fetch r.dispensedBy where r.dispensedAt >= :from and r.dispensedAt < :to order by r.dispensedAt") List<RestrictedDrugRegister> listBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);'],
'SalesReturn':['@Query(value = "select r from SalesReturn r join fetch r.sale order by r.id desc", countQuery = "select count(r) from SalesReturn r") Page<SalesReturn> recent(Pageable p);'],
'SalesReturnItem':['@Query("select i from SalesReturnItem i join fetch i.saleItem si join fetch si.medicine join fetch i.batch where i.salesReturn.id = :id") List<SalesReturnItem> findByReturn(@Param("id") Long id);','@Query("select coalesce(sum(i.returnQuantity), 0) from SalesReturnItem i where i.saleItem.id = :id and i.salesReturn.status <> \'REJECTED\'") BigDecimal returnedQuantity(@Param("id") Long saleItemId);'],
'PurchaseReturn':['@Query(value = "select r from PurchaseReturn r join fetch r.supplier order by r.id desc", countQuery = "select count(r) from PurchaseReturn r") Page<PurchaseReturn> recent(Pageable p);'],
'PurchaseReturnItem':['@Query("select i from PurchaseReturnItem i join fetch i.batch b join fetch b.medicine where i.purchaseReturn.id = :id") List<PurchaseReturnItem> findByReturn(@Param("id") Long id);'],
'Notification':['@Query(value = "select n from Notification n where n.recipient is null or n.recipient.id = :uid order by n.id desc", countQuery = "select count(n) from Notification n where n.recipient is null or n.recipient.id = :uid") Page<Notification> forUser(@Param("uid") Long uid, Pageable p);',
 '@Query("select count(n) from Notification n where n.read = false and (n.recipient is null or n.recipient.id = :uid)") long countUnread(@Param("uid") Long uid);',
 '@Query("select count(n) > 0 from Notification n where n.notificationType = :t and n.referenceType = :rt and n.referenceId = :rid and n.createdAt >= :since") boolean existsRecent(@Param("t") String type, @Param("rt") String refType, @Param("rid") Long refId, @Param("since") LocalDateTime since);',
 '@Modifying @Query("update Notification n set n.read = true where n.read = false and (n.recipient is null or n.recipient.id = :uid)") int markAllRead(@Param("uid") Long uid);'],
'ReorderSuggestion':['@Query(value = "select r from ReorderSuggestion r join fetch r.medicine left join fetch r.suggestedSupplier order by r.id desc", countQuery = "select count(r) from ReorderSuggestion r") Page<ReorderSuggestion> recent(Pageable p);','Optional<ReorderSuggestion> findFirstByMedicineIdAndStatus(Long medicineId, String status);'],
'SystemSetting':['Optional<SystemSetting> findBySettingKey(String key);','List<SystemSetting> findAllByOrderBySettingKey();'],
}
IMPORTS=['java.math.BigDecimal','java.time.LocalDate','java.time.LocalDateTime','java.util.*','com.pharmasmart.constants.BatchStatus','com.pharmasmart.entity.*','jakarta.persistence.LockModeType',
 'org.springframework.data.domain.Page','org.springframework.data.domain.Pageable','org.springframework.data.jpa.repository.*','org.springframework.data.repository.query.Param']
def gen_repo(name):
    ms=REPO.get(name,[])
    base='JpaRepository<%s, Long>'%name
    imps=list(IMPORTS)
    if name=='AuditLog': return None
    o=['package com.pharmasmart.repository;','']+['import %s;'%i for i in imps]+['','public interface %sRepository extends %s {'%(name,base)]
    for m in ms: o.append('    '+m)
    o+=['}','']
    return '\n'.join(o)
os.makedirs(ROOT+'entity',exist_ok=True); os.makedirs(ROOT+'repository',exist_ok=True)
for n in E:
    open(ROOT+'entity/%s.java'%n,'w').write(gen_entity(n))
    r=gen_repo(n)
    if r: open(ROOT+'repository/%sRepository.java'%n,'w').write(r)
open(ROOT+'repository/AuditLogRepository.java','w').write('''package com.pharmasmart.repository;

import java.util.List;

import com.pharmasmart.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Deliberately NOT a JpaRepository: only insert and read operations exist, so no code path can update or delete audit rows. */
public interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog log);

    @Query(value = "select a from AuditLog a left join fetch a.user where (:action = '' or a.action = :action) and (:entity = '' or a.entityName = :entity) order by a.id desc",
            countQuery = "select count(a) from AuditLog a where (:action = '' or a.action = :action) and (:entity = '' or a.entityName = :entity)")
    Page<AuditLog> search(@Param("action") String action, @Param("entity") String entity, Pageable p);

    @Query("select a from AuditLog a left join fetch a.user where a.entityName = :entity and a.entityId = :id order by a.id desc")
    List<AuditLog> history(@Param("entity") String entity, @Param("id") Long id);
}
''')
print(len(E),'entities')
